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

import org.dmp.db.krb5.AuthModelKerberosCredentials;
import org.jkiss.dbeaver.model.meta.Property;

/**
 * Credentials of the Presto/Trino Kerberos models: the shared fields plus the ones only this
 * driver family reads. Trino refuses to connect without a remote service name, and the SSL
 * keystore is its way of presenting a client certificate.
 */
public class TrinoAuthModelKerberosCredentials extends AuthModelKerberosCredentials {

    private String serviceName;
    private boolean useSslJks;
    private String sslJksPath;
    private String sslJksPassword;

    @Property(order = 10, nonSecuredProperty = true)
    public String getServiceName() {
        return this.serviceName;
    }

    public void setServiceName(String serviceName) {
        this.serviceName = serviceName;
    }

    @Property(order = 11, nonSecuredProperty = true)
    public boolean isUseSslJks() {
        return this.useSslJks;
    }

    public void setUseSslJks(boolean useSslJks) {
        this.useSslJks = useSslJks;
    }

    @Property(order = 12, nonSecuredProperty = true)
    public String getSslJksPath() {
        return this.sslJksPath;
    }

    public void setSslJksPath(String sslJksPath) {
        this.sslJksPath = sslJksPath;
    }

    @Property(order = 13, password = true)
    public String getSslJksPassword() {
        return this.sslJksPassword;
    }

    public void setSslJksPassword(String sslJksPassword) {
        this.sslJksPassword = sslJksPassword;
    }
}
