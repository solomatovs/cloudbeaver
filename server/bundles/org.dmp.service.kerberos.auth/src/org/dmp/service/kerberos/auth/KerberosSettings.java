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
package org.dmp.service.kerberos.auth;

import io.cloudbeaver.utils.ServletAppUtils;
import org.jkiss.code.Nullable;

import java.nio.file.Files;
import java.nio.file.Path;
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
     * Kerberos debug tracing: the {@code krb-debug} configuration flag, falling back to the
     * standard {@code sun.security.krb5.debug} system property (JAVA_OPTS deployments).
     */
    public static boolean isDebug() {
        String v = fromConfig(KerberosConstants.PARAM_DEBUG);
        if (!CommonUtils.isEmpty(v)) {
            return CommonUtils.toBoolean(v);
        }
        return Boolean.getBoolean(SYSPROP_KRB5_DEBUG);
    }

    private static final String SYSPROP_KRB5_CONF = "java.security.krb5.conf";
    private static final String SYSPROP_KRB5_DEBUG = "sun.security.krb5.debug";

    /**
     * Pushes the UI-configured {@code krb-krb5-conf}/{@code krb-debug} values into the JVM
     * system properties the Kerberos stack reads. Called before every JAAS login and acceptor
     * (re)build: JAAS logins run with {@code refreshKrb5Config=true}, so a changed krb5.conf
     * path is picked up by sun.security.krb5.Config on the next login — no restart needed.
     * When the configuration leaves a value empty, the JVM-level setting (JAVA_OPTS) is
     * left untouched. JGSS classes that latched the debug flag at class-load keep their
     * initial value until restart — best effort by design.
     */
    public static void applyJvmSettings() {
        String conf = fromConfig(KerberosConstants.PARAM_KRB5_CONF);
        if (!CommonUtils.isEmpty(conf)) {
            if (!Files.isReadable(Path.of(conf))) {
                log.warn("Kerberos krb5.conf from provider configuration is missing or not readable: " + conf);
            } else if (!conf.equals(System.getProperty(SYSPROP_KRB5_CONF))) {
                log.debug("Kerberos: switching krb5.conf to provider-configured " + conf);
                System.setProperty(SYSPROP_KRB5_CONF, conf);
            }
        }
        String debug = fromConfig(KerberosConstants.PARAM_DEBUG);
        if (!CommonUtils.isEmpty(debug)) {
            System.setProperty(SYSPROP_KRB5_DEBUG, String.valueOf(CommonUtils.toBoolean(debug)));
        }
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
