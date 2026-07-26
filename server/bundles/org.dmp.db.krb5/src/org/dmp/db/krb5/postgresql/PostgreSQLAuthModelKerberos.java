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
package org.dmp.db.krb5.postgresql;

import java.util.Properties;
import org.dmp.db.krb5.AuthModelKerberos;
import org.dmp.db.krb5.AuthModelKerberosCredentials;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.connection.DBPConnectionConfiguration;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;

public class PostgreSQLAuthModelKerberos extends AuthModelKerberos {

    /**
     * Subject-bound identity: the core model builds a per-connection Subject and
     * {@code JDBCConnectionOpener} runs the driver's connect inside {@code Subject.doAs}, where
     * pgjdbc's MakeGSS picks its credentials from the ambient Subject. pgjdbc has no property
     * accepting a GSSCredential object (checked against 42.5), so EXPLICIT_CREDENTIAL is not an
     * option here.
     */
    @Override
    protected boolean isUseAuthSubject(DBPDataSourceContainer dataSource) {
        return true;
    }

    @Override
    public Object initAuthentication(DBRProgressMonitor monitor, DBPDataSource dataSource, AuthModelKerberosCredentials credentials, DBPConnectionConfiguration configuration, Properties connProperties) throws DBException {
        // Without this pgjdbc performs its OWN JAAS login against the JVM-global Configuration —
        // i.e. under whichever Kerberos connection authenticated last, across all web users
        // (multiuser scenario S2). With jaasLogin=false the driver must take the credentials
        // from the ambient Subject, and fails visibly when there is none instead of silently
        // borrowing a foreign identity.
        connProperties.setProperty("jaasLogin", "false");
        return super.initAuthentication(monitor, dataSource, credentials, configuration, connProperties);
    }
}
