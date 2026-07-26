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
import org.dmp.db.krb5.SpnegoTokenSupplier;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.connection.DBPConnectionConfiguration;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;

/**
 * Kerberos authentication for ClickHouse.
 * <p>
 * ClickHouse authenticates Kerberos users over its HTTP interface only (SPNEGO), the JDBC
 * driver has no Kerberos support of its own, and ClickHouse accepts each SPNEGO token exactly
 * once — a static {@code Authorization} header is refused as a replay from the second request
 * onwards. So every request needs its own preemptive token, in two phases:
 * <ol>
 * <li><b>Connect.</b> A one-shot fresh token goes into the JDBC properties here (the driver
 * turns any {@code http_header_<Name>} property into an HTTP header). The v2
 * {@code ConnectionImpl} constructor makes exactly one HTTP request ({@code loadServerInfo}),
 * which this token covers. {@code initAuthentication} runs for every physical connection of
 * the pool, so each connect gets its own token.</li>
 * <li><b>Everything after.</b> {@link ClickHouseSpnegoConnectionConfigurer} replaces the spent
 * token inside the driver's {@code Client.configuration} with a
 * {@link SpnegoTokenSupplier.DynamicSpnegoHeader}: the driver renders header values with
 * {@code String.valueOf(value)} per request, so the object yields a fresh token every time.</li>
 * </ol>
 * With a real {@code Authorization} header the driver itself drops
 * {@code X-ClickHouse-User/Key}, and the v2 client keeps its full feature set — proper
 * metadata and the streaming {@code Client.insert(...)} used by the CSV import. The server
 * must be reached through an HTTPS endpoint whose host name matches the SPN in the server's
 * keytab.
 */
public class ClickHouseAuthModelKerberos extends AuthModelKerberos {

    public static final String AUTH_MODEL_ID = "clickhouse_krb5";

    @Override
    public AuthModelKerberosCredentials createCredentials() {
        AuthModelKerberosCredentials credentials = new ClickHouseAuthModelKerberosCredentials();
        credentials.setKrb5ConfPath(DEFAULT_KRB5_CONF);
        return credentials;
    }

    @Override
    public Object initAuthentication(DBRProgressMonitor monitor, DBPDataSource dataSource, AuthModelKerberosCredentials credentials, DBPConnectionConfiguration configuration, Properties connProperties) throws DBException {
        // super installs krb5.conf/JAAS system properties and obtains the TGT — the token
        // generation below and every later per-request token depend on that state
        Object result = super.initAuthentication(monitor, dataSource, credentials, configuration, connProperties);
        connProperties.setProperty("ssl", "true");
        try {
            connProperties.setProperty("http_header_Authorization",
                SpnegoTokenSupplier.negotiateHeader(configuration.getHostName()));
        } catch (RuntimeException e) {
            throw new DBException(e.getMessage(), e);
        }
        // A user name would make the driver authenticate on its own (Basic / X-ClickHouse-User)
        // and the server rejects that combined with an Authorization header.
        connProperties.remove("user");
        connProperties.remove("password");
        return result;
    }

    /**
     * JGSS does its own JAAS login under this fixed entry name when
     * {@code javax.security.auth.useSubjectCredsOnly} is false (which the core model sets), so
     * the generated JAAS file has to declare exactly this entry.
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
