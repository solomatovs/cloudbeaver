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
package org.dmp.db.krb5.trino;

import java.util.Properties;
import org.dmp.db.krb5.AuthModelKerberos;
import org.dmp.db.krb5.AuthModelKerberosCredentials;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.connection.DBPConnectionConfiguration;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.utils.CommonUtils;

public class TrinoAuthModelKerberos extends AuthModelKerberos implements PrestoAuthModelKerberosConstants {

    /**
     * The driver runs SPNEGO itself from the per-connection ccache
     * ({@code KerberosCredentialCachePath}) with a PRIVATE JAAS configuration built in driver
     * code — it never reads the JVM-global one, so the historical jaas-file generation for this
     * model was pure pollution of shared state (multiuser scenario S3).
     */
    @Override
    protected IdentityBinding getIdentityBinding(DBPDataSourceContainer dataSource) {
        return IdentityBinding.DRIVER_MANAGED;
    }

    @Override
    public AuthModelKerberosCredentials createCredentials() {
        AuthModelKerberosCredentials credentials = new TrinoAuthModelKerberosCredentials();
        credentials.setKrb5ConfPath(DEFAULT_KRB5_CONF);
        return credentials;
    }

    @Override
    public AuthModelKerberosCredentials loadCredentials(DBPDataSourceContainer dataSource, DBPConnectionConfiguration configuration) {
        AuthModelKerberosCredentials credentials = super.loadCredentials(dataSource, configuration);
        loadPrestoCredentials(credentials, configuration);
        return credentials;
    }

    @Override
    public void saveCredentials(DBPDataSourceContainer dataSource, DBPConnectionConfiguration configuration, AuthModelKerberosCredentials credentials) {
        savePrestoCredentials(credentials, configuration);
        super.saveCredentials(dataSource, configuration, credentials);
    }

    @Override
    public Object initAuthentication(DBRProgressMonitor monitor, DBPDataSource dataSource, AuthModelKerberosCredentials credentials, DBPConnectionConfiguration configuration, Properties connProperties) throws DBException {
        super.initAuthentication(monitor, dataSource, credentials, configuration, connProperties);
        connProperties.setProperty("user", credentials.getUserName());
        setPrestoProperties(connProperties, credentials);
        return credentials;
    }

    static void loadPrestoCredentials(AuthModelKerberosCredentials credentials, DBPConnectionConfiguration configuration) {
        if (!(credentials instanceof TrinoAuthModelKerberosCredentials presto)) {
            return;
        }
        presto.setServiceName(configuration.getAuthProperty(SERVICE_NAME));
        presto.setUseSslJks(CommonUtils.getBoolean(configuration.getAuthProperty(USE_SSL_JKS), false));
        presto.setSslJksPath(configuration.getAuthProperty(SSL_JKS_PATH));
        presto.setSslJksPassword(configuration.getAuthProperty(SSL_JKS_PASSWORD));
    }

    static void savePrestoCredentials(AuthModelKerberosCredentials credentials, DBPConnectionConfiguration configuration) {
        if (!(credentials instanceof TrinoAuthModelKerberosCredentials presto)) {
            return;
        }
        configuration.setAuthProperty(SERVICE_NAME, presto.getServiceName());
        configuration.setAuthProperty(USE_SSL_JKS, String.valueOf(presto.isUseSslJks()));
        configuration.setAuthProperty(SSL_JKS_PATH, presto.getSslJksPath());
        configuration.setAuthProperty(SSL_JKS_PASSWORD, presto.getSslJksPassword());
    }

    /**
     * Fills in the properties the Presto/Trino JDBC driver needs. The credential cache is the
     * temporary file the core model just filled, and the service name falls back to Trino's own
     * default when the form leaves it empty.
     * <p>
     * {@code KerberosConfigPath} matters more here than for other drivers: Trino speaks HTTP and
     * runs a SPNEGO handshake per request, so the driver needs the realm long after the connection
     * is open. Without it every query after the initial connect fails with "Cannot locate default
     * realm".
     */
    static void setPrestoProperties(Properties connProperties, AuthModelKerberosCredentials credentials) {
        connProperties.setProperty("SSL", "true");
        if (credentials instanceof TrinoAuthModelKerberosCredentials presto && presto.isUseSslJks()) {
            connProperties.setProperty("SSLKeyStorePath", CommonUtils.notEmpty(presto.getSslJksPath()));
            connProperties.setProperty("SSLKeyStorePassword", CommonUtils.notEmpty(presto.getSslJksPassword()));
        }
        String serviceName = credentials instanceof TrinoAuthModelKerberosCredentials presto
            && !CommonUtils.isEmpty(presto.getServiceName())
            ? presto.getServiceName()
            : DEFAULT_SERVICE_NAME;
        connProperties.setProperty("KerberosRemoteServiceName", serviceName);
        // The driver builds a KerberosPrincipal out of this string, and an unqualified name sends
        // it looking for a default realm it has no way to know yet ("Cannot locate default realm").
        connProperties.setProperty("KerberosPrincipal", credentials.getPrincipal());
        String ccPath = credentials.getResolvedTicketCachePath();
        if (!CommonUtils.isEmpty(ccPath)) {
            connProperties.setProperty("KerberosCredentialCachePath", ccPath);
        }
        connProperties.setProperty("KerberosUseCanonicalHostname", "false");
        connProperties.setProperty("KerberosConfigPath", credentials.getKrb5ConfPath());
    }
}
