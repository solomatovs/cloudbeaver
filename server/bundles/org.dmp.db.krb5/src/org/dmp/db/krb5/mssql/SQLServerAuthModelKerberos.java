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
package org.dmp.db.krb5.mssql;

import java.util.Properties;
import org.dmp.db.krb5.AuthModelKerberos;
import org.dmp.db.krb5.AuthModelKerberosCredentials;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.connection.DBPConnectionConfiguration;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;

public class SQLServerAuthModelKerberos extends AuthModelKerberos {
    public static final String ID = "sqlserver_kerberos";

    @Override
    public AuthModelKerberosCredentials createCredentials() {
        AuthModelKerberosCredentials credentials = new SQLServerAuthModelKerberosCredentials();
        credentials.setKrb5ConfPath(DEFAULT_KRB5_CONF);
        return credentials;
    }

    /**
     * The connection's identity is handed to the driver as an explicit {@code GSSCredential}
     * object ({@code gsscredential} property, supported since mssql-jdbc 6.2): the driver skips
     * its own JAAS login entirely, so the JVM-global JAAS configuration neither affects this
     * connection nor gets clobbered by it (multiuser scenarios S1/S2).
     */
    @Override
    protected IdentityBinding getIdentityBinding(DBPDataSourceContainer dataSource) {
        return IdentityBinding.EXPLICIT_CREDENTIAL;
    }

    @Override
    public Object initAuthentication(DBRProgressMonitor monitor, DBPDataSource dataSource, AuthModelKerberosCredentials credentials, DBPConnectionConfiguration configuration, Properties connProperties) throws DBException {
        Object result = super.initAuthentication(monitor, dataSource, credentials, configuration, connProperties);
        // The login is whoever the ticket says it is; EE also puts userName/password here, but the
        // server ignores both under JavaKerberos (verified: connecting under another name still
        // lands on the principal's login).
        connProperties.put("integratedSecurity", String.valueOf(true));
        connProperties.put("authenticationScheme", "JavaKerberos");
        // put(), not setProperty(): the value is an object. The driver treats a user-supplied
        // credential as authoritative (isUserCreatedCredential) and performs no JAAS login.
        connProperties.put("gsscredential", credentials.getInitiatorCredential());
        return result;
    }
}
