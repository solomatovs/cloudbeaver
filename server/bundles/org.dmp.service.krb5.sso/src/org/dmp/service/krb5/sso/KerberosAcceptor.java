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
package org.dmp.service.krb5.sso;

import org.dmp.db.krb5.delegation.KerberosJaasLogin;
import org.jkiss.code.NotNull;
import org.jkiss.dbeaver.DBException;
import org.jkiss.utils.CommonUtils;

import javax.security.auth.Subject;

/**
 * Shared SPNEGO acceptor identity: owns the keytab-login Subject used to accept client
 * tokens. One instance serves both the /sso/kerberos servlet and the opportunistic
 * session handler. The Subject is rebuilt whenever the effective acceptor settings
 * (SPN list, keytab, krb5.conf) change — so edits saved through the Identity Providers
 * admin UI take effect on the next login without a server restart.
 */
final class KerberosAcceptor {

    private static final KerberosAcceptor INSTANCE = new KerberosAcceptor();

    @NotNull
    static KerberosAcceptor getInstance() {
        return INSTANCE;
    }

    private Subject subject;
    private String settingsKey; // spn|keytab|krb5.conf the cached subject was built from

    private KerberosAcceptor() {
    }

    /**
     * The acceptor Subject holding keys for all configured SPNs.
     * Settings: provider custom configuration first, env/system property fallback
     * (CB_KRB_SPN, CB_KRB_KEYTAB) for headless deployments; CB_KRB_SPN may list several
     * comma-separated SPNs — all go into one subject.
     */
    @NotNull
    synchronized Subject getSubject() throws DBException {
        KerberosSettings.applyJvmSettings();
        String spn = KerberosSettings.getServicePrincipals();
        String keytab = KerberosSettings.getServiceKeytab();
        if (CommonUtils.isEmpty(spn) || CommonUtils.isEmpty(keytab)) {
            throw new DBException("Kerberos acceptor is not configured: set '"
                + KerberosConstants.PARAM_SERVICE_PRINCIPAL + "'/'" + KerberosConstants.PARAM_KEYTAB
                + "' in the provider configuration or CB_KRB_SPN/CB_KRB_KEYTAB env");
        }
        String key = spn + "|" + keytab + "|" + System.getProperty("java.security.krb5.conf");
        if (subject == null || !key.equals(settingsKey)) {
            Subject built = null;
            for (String principal : spn.split(",")) {
                principal = principal.trim();
                if (principal.isEmpty()) {
                    continue;
                }
                built = KerberosJaasLogin.loginFromKeytab(principal, keytab, false, built, KerberosSettings.isDebug());
            }
            if (built == null) {
                throw new DBException("No Kerberos acceptor principals configured");
            }
            subject = built;
            settingsKey = key;
        }
        return subject;
    }
}
