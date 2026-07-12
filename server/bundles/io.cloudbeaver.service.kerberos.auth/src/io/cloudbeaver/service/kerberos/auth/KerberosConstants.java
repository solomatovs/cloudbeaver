/*
 * DBeaver - Universal Database Manager
 * Copyright (C) 2010-2026 DBeaver Corp and others
 *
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
package io.cloudbeaver.service.kerberos.auth;

public interface KerberosConstants {

    String PROVIDER_ID = "kerberos";

    // <credentials> property ids
    String CRED_USER = "user";

    // <configuration> property ids
    String PARAM_REALM = "krb-realm";
    String PARAM_SERVICE_PRINCIPAL = "krb-service-principal";
    // Account principal used as the S4U delegation initiator (AS-REQ). In AD an SPN is an
    // alias and cannot be a client name, so this must be the account UPN/sAMAccountName
    // (e.g. cloudbeaver-svc@REALM), distinct from the acceptor SPN.
    String PARAM_ACCOUNT_PRINCIPAL = "krb-account-principal";
    String PARAM_KEYTAB = "krb-keytab";
    String PARAM_KRB5_CONF = "krb-krb5-conf";
    String PARAM_DEBUG = "krb-debug";
}
