/*
 * Copyright 2025 DBeaver Corp.
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.dmp.db.krb5.clickhouse;

import java.util.Properties;
import org.dmp.db.krb5.AuthModelKerberos;
import org.dmp.db.krb5.AuthModelKerberosCredentials;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.connection.DBPConnectionConfiguration;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;

/**
 * Kerberos authentication for ClickHouse.
 * <p>
 * ClickHouse authenticates Kerberos users over its HTTP interface only (SPNEGO), and the
 * ClickHouse JDBC driver has no Kerberos support of its own in any released version. What does
 * work is the JDK's own HTTP stack: {@code sun.net.www.protocol.http} implements the Negotiate
 * scheme and renegotiates per request, which is what ClickHouse requires — a SPNEGO token is
 * accepted exactly once, so a statically injected {@code Authorization} header is refused as a
 * replay from the second request onwards.
 * <p>
 * Hence the three properties below, plus the v1 client: the default v2 client cannot use the
 * {@code HTTP_URL_CONNECTION} provider at all. The connection itself is opened inside
 * {@code Subject.doAs} (see {@link #isUseAuthSubject}), which is how the driver's HTTP stack gets
 * the ticket.
 * <p>
 * The server must be reached through an endpoint that answers with a
 * {@code WWW-Authenticate: Negotiate} challenge: ClickHouse's own 8123 offers only {@code Basic},
 * so the JDK never starts SPNEGO against it. The host name must match the SPN in the server's
 * keytab.
 */
public class ClickHouseAuthModelKerberos extends AuthModelKerberos {

    /**
     * Read by {@code ClickHouseDriver.isV2()} through {@code System.getProperty} on every call,
     * so setting it around the connect window is enough — it cannot be passed as a JDBC property.
     */
    private static final String V1_DRIVER_PROPERTY = "clickhouse.jdbc.v1";

    @Override
    public AuthModelKerberosCredentials createCredentials() {
        AuthModelKerberosCredentials credentials = new ClickHouseAuthModelKerberosCredentials();
        credentials.setKrb5ConfPath(DEFAULT_KRB5_CONF);
        return credentials;
    }

    @Override
    public Object initAuthentication(DBRProgressMonitor monitor, DBPDataSource dataSource, AuthModelKerberosCredentials credentials, DBPConnectionConfiguration configuration, Properties connProperties) throws DBException {
        // The service ticket for HTTP/<host> is requested by the JDK itself, well after the
        // connection is open, so it relies on java.security.krb5.conf that the core model sets
        // from the connection and no longer clears.
        Object result = super.initAuthentication(monitor, dataSource, credentials, configuration, connProperties);
        System.setProperty(V1_DRIVER_PROPERTY, "true");
        connProperties.setProperty("http_connection_provider", "HTTP_URL_CONNECTION");
        // Without this the driver identifies the user with an X-ClickHouse-User header, and the
        // server rejects that combined with an Authorization header.
        connProperties.setProperty("http_use_basic_auth", "true");
        connProperties.setProperty("ssl", "true");
        // Compensates for the v1 fallback above. DBeaver's ClickhouseDataSource.isOmitCatalog()
        // returns true for drivers 0.8+, i.e. it never asks for catalogs and expects databases to
        // arrive as schemas — the v2 layout. The v1 client defaults to databaseTerm=catalog, so
        // getSchemas() answers with an empty result set without even reaching the server: no
        // catalogs, no schemas, and the whole metadata model collapses into a container named
        // after the connection ("... WHERE database = 'ClickHouse Kerberos (ch01)'"). SQL still
        // runs, but anything resolving names through the model - the navigator tree, AI functions
        // - sees a database without tables.
        connProperties.setProperty("databaseTerm", "schema");
        // A user name would make the driver send a Basic challenge response, and the JDK never
        // falls through to Negotiate after that.
        connProperties.remove("user");
        connProperties.remove("password");
        return result;
    }

    @Override
    public void endAuthentication(DBPDataSourceContainer dataSource, DBPConnectionConfiguration configuration, Properties connProperties) {
        System.clearProperty(V1_DRIVER_PROPERTY);
        super.endAuthentication(dataSource, configuration, connProperties);
    }

    /**
     * The JDK's Negotiate implementation does its own JAAS login under this fixed entry name when
     * {@code javax.security.auth.useSubjectCredsOnly} is false (which the core model sets), so the
     * generated JAAS file has to declare exactly this entry. Handing the driver a Subject instead
     * does not help: the HTTP stack never looks at it, and the request goes out unauthenticated —
     * ClickHouse then reports "default: Authentication failed".
     */
    @Override
    protected String getLoginModuleName(DBPDataSource dataSource, AuthModelKerberosCredentials credentials) {
        return "com.sun.security.jgss.krb5.initiate";
    }

    @Override
    protected boolean isUserNameNeeded(DBPDataSourceContainer dataSourceContainer) {
        return false;
    }

    @Override
    protected boolean isUserPasswordNeeded(DBPDataSourceContainer dataSourceContainer) {
        return false;
    }
}
