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

import org.dmp.db.krb5.AuthModelKerberosCredentials;
import org.jkiss.dbeaver.model.meta.Property;

/**
 * Credentials of the ClickHouse Kerberos model.
 * <p>
 * ClickHouse identifies the user from the SPNEGO ticket alone, and the model strips {@code user}
 * from the connection properties on purpose — sending it makes the driver answer the Basic
 * challenge and the JDK never falls through to Negotiate. A field for it would therefore be a
 * field that does nothing.
 */
public class ClickHouseAuthModelKerberosCredentials extends AuthModelKerberosCredentials {

    @Property(hidden = true)
    @Override
    public String getUserName() {
        return super.getUserName();
    }
}
