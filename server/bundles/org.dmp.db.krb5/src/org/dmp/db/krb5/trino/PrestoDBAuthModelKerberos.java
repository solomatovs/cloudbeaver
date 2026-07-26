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

/**
 * PrestoDB flavour of the Kerberos auth model. It shares everything with
 * {@link TrinoAuthModelKerberos}; kept as its own class because EE has one, and because the two
 * products can drift apart.
 */
public class PrestoDBAuthModelKerberos extends AuthModelKerberos {

    /** Same driver-managed SPNEGO as Trino — see {@link TrinoAuthModelKerberos#getIdentityBinding}. */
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
        TrinoAuthModelKerberos.loadPrestoCredentials(credentials, configuration);
        return credentials;
    }

    @Override
    public void saveCredentials(DBPDataSourceContainer dataSource, DBPConnectionConfiguration configuration, AuthModelKerberosCredentials credentials) {
        TrinoAuthModelKerberos.savePrestoCredentials(credentials, configuration);
        super.saveCredentials(dataSource, configuration, credentials);
    }

    @Override
    public Object initAuthentication(DBRProgressMonitor monitor, DBPDataSource dataSource, AuthModelKerberosCredentials credentials, DBPConnectionConfiguration configuration, Properties connProperties) throws DBException {
        super.initAuthentication(monitor, dataSource, credentials, configuration, connProperties);
        connProperties.setProperty("user", credentials.getUserName());
        TrinoAuthModelKerberos.setPrestoProperties(connProperties, credentials);
        return credentials;
    }
}
