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

import org.dmp.db.krb5.AuthModelKerberosCredentials;
import org.jkiss.dbeaver.model.meta.Property;

/**
 * Credentials of the SQL Server Kerberos model.
 * <p>
 * With {@code authenticationScheme=JavaKerberos} the login is whoever the ticket says it is, and
 * the user name in the connection properties is ignored: connecting with a different name still
 * lands on the ticket's login (verified against the server — {@code SUSER_NAME()} keeps returning
 * the principal). A field for it would only look like it does something.
 */
public class SQLServerAuthModelKerberosCredentials extends AuthModelKerberosCredentials {

    @Property(hidden = true)
    @Override
    public String getUserName() {
        return super.getUserName();
    }
}
