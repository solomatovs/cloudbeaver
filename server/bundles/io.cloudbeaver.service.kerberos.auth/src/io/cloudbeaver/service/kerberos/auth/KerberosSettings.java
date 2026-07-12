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

import io.cloudbeaver.utils.ServletAppUtils;
import org.jkiss.code.Nullable;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.security.SMAuthProviderCustomConfiguration;
import org.jkiss.utils.CommonUtils;

/**
 * Resolves Kerberos runtime settings from the provider custom configuration, falling back
 * to system properties / environment variables (headless deployments):
 * CB_KRB_SPN (comma-separated for multiple acceptor SPNs), CB_KRB_KEYTAB, CB_KRB_REALM.
 */
public final class KerberosSettings {

    private static final Log log = Log.getLog(KerberosSettings.class);

    private KerberosSettings() {
    }

    /** All acceptor SPNs (comma-separated in config), for the SPNEGO acceptor Subject. */
    @Nullable
    public static String getServicePrincipals() {
        String spn = fromConfig(KerberosConstants.PARAM_SERVICE_PRINCIPAL);
        return CommonUtils.isEmpty(spn) ? fromEnv("cb.krb.spn", "CB_KRB_SPN") : spn;
    }

    /** The primary service principal (first SPN), used as the delegating initiator. */
    @Nullable
    public static String getServicePrincipal() {
        String all = getServicePrincipals();
        if (CommonUtils.isEmpty(all)) {
            return null;
        }
        return all.split(",")[0].trim();
    }

    /**
     * Account principal used as the S4U delegation initiator (does the AS-REQ). In AD the
     * acceptor SPN is only an alias and cannot be a client name, so this is the account
     * UPN/sAMAccountName. Falls back to CB_KRB_ACCOUNT env, then to the primary SPN.
     */
    @Nullable
    public static String getAccountPrincipal() {
        String account = fromConfig(KerberosConstants.PARAM_ACCOUNT_PRINCIPAL);
        if (CommonUtils.isEmpty(account)) {
            account = fromEnv("cb.krb.account", "CB_KRB_ACCOUNT");
        }
        return CommonUtils.isEmpty(account) ? getServicePrincipal() : account;
    }

    @Nullable
    public static String getServiceKeytab() {
        String keytab = fromConfig(KerberosConstants.PARAM_KEYTAB);
        return CommonUtils.isEmpty(keytab) ? fromEnv("cb.krb.keytab", "CB_KRB_KEYTAB") : keytab;
    }

    @Nullable
    public static String getRealm() {
        String realm = fromConfig(KerberosConstants.PARAM_REALM);
        return CommonUtils.isEmpty(realm) ? fromEnv("cb.krb.realm", "CB_KRB_REALM") : realm;
    }

    /**
     * Builds a full principal from a short user name. If already qualified (has '@'),
     * returned as is; otherwise the configured realm is appended.
     */
    public static String toUserPrincipal(String userName) {
        if (userName == null || userName.indexOf('@') > 0) {
            return userName;
        }
        String realm = getRealm();
        return CommonUtils.isEmpty(realm) ? userName : userName + "@" + realm;
    }

    /**
     * Whether a bare unauthenticated root navigation is auto-redirected to /sso/kerberos.
     * Enabled by default; set CB_KRB_SSO_REDIRECT=false (or system prop cb.krb.sso-redirect)
     * to disable and always show the CloudBeaver login form.
     */
    public static boolean isSsoRedirectEnabled() {
        String v = fromEnv("cb.krb.sso-redirect", "CB_KRB_SSO_REDIRECT");
        return CommonUtils.isEmpty(v) || CommonUtils.toBoolean(v);
    }

    /**
     * TTL (seconds) of the "identity verified" cookie set after an SSO login. Within this
     * window a full page reload is NOT re-verified against the Kerberos ticket (loop guard);
     * after it, a reload re-checks so a changed domain identity is picked up. Default 30s;
     * 0 disables re-verification (authenticated Kerberos sessions are never re-challenged).
     * Override with CB_KRB_SSO_VERIFY_TTL / system prop cb.krb.sso-verify-ttl.
     */
    public static int getSsoVerifyTtlSeconds() {
        String v = fromEnv("cb.krb.sso-verify-ttl", "CB_KRB_SSO_VERIFY_TTL");
        return CommonUtils.isEmpty(v) ? 30 : CommonUtils.toInt(v, 30);
    }

    /**
     * Resolve a CloudBeaver auth role from the user's AD group SIDs, using a "SID=role"
     * mapping. Entries are separated by newline, comma or semicolon; the FIRST entry whose
     * SID is present in the user's groups wins (list higher-privilege roles first).
     * Source: provider config parameter {@code krb-role-map}, then env CB_KRB_ROLE_MAP.
     * Returns null when nothing maps.
     */
    @Nullable
    public static String resolveRoleForGroups(
        @Nullable SMAuthProviderCustomConfiguration providerConfig,
        @Nullable java.util.List<String> groupSids
    ) {
        if (groupSids == null || groupSids.isEmpty()) {
            return null;
        }
        String map = providerConfig == null ? null
            : CommonUtils.toString(providerConfig.getParameters().get(KerberosConstants.PARAM_ROLE_MAP), null);
        if (CommonUtils.isEmpty(map)) {
            map = fromEnv("cb.krb.role-map", "CB_KRB_ROLE_MAP");
        }
        if (CommonUtils.isEmpty(map)) {
            return null;
        }
        java.util.Set<String> groups = new java.util.HashSet<>(groupSids);
        for (String entry : map.split("[\\r\\n,;]+")) {
            String e = entry.trim();
            if (e.isEmpty()) {
                continue;
            }
            int eq = e.indexOf('=');
            if (eq <= 0) {
                continue;
            }
            String sid = e.substring(0, eq).trim();
            String role = e.substring(eq + 1).trim();
            if (!role.isEmpty() && groups.contains(sid)) {
                return role;
            }
        }
        return null;
    }

    @Nullable
    private static String fromConfig(String paramId) {
        try {
            SMAuthProviderCustomConfiguration cfg = ServletAppUtils.getAuthApplication()
                .getAuthConfiguration()
                .getAuthCustomConfigurations().stream()
                .filter(c -> KerberosConstants.PROVIDER_ID.equals(c.getProvider()))
                .findFirst()
                .orElse(null);
            return cfg == null ? null : CommonUtils.toString(cfg.getParameters().get(paramId), null);
        } catch (Exception e) {
            log.debug("Cannot read kerberos provider configuration: " + e.getMessage());
            return null;
        }
    }

    @Nullable
    private static String fromEnv(String sysProp, String envVar) {
        String v = System.getProperty(sysProp);
        if (CommonUtils.isEmpty(v)) {
            v = System.getenv(envVar);
        }
        return CommonUtils.isEmpty(v) ? null : v;
    }
}
