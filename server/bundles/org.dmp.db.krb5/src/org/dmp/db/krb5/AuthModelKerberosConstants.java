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
package org.dmp.db.krb5;

/**
 * Keys under which the shared Kerberos settings are stored in a connection configuration, plus the
 * driver parameters the core model reads. Settings that only one driver family understands live
 * with that family — see {@code org.dmp.db.krb5.trino.PrestoAuthModelKerberosConstants}.
 */
public interface AuthModelKerberosConstants {

    // Connection auth-properties.
    String PRINCIPAL = "krb5.user";
    /** Derived from the principal; stored so that the saved configuration reads on its own. */
    String REALM = "krb5.realm";
    String KRB5_CONF_PATH = "krb5.conf.path";
    String DEBUG = "krb5.debug";

    // Driver parameters, declared by CE driver plugins.
    String PARAM_KRB5_LOGIN_MODULE = "krb5.loginModule";
    String PARAM_SEND_USER_TO_DATABASE = "krb5.sendUserNameToDatabase";
    String PARAM_SEND_PASSWORD_TO_DATABASE = "krb5.sendPasswordToDatabase";

    String DEFAULT_LOGIN_MODULE_NAME = "Krb5ConnectorContext";
    /** Where a Linux Kerberos client keeps its configuration; also the default offered in the form. */
    String DEFAULT_KRB5_CONF = "/etc/krb5.conf";
}
