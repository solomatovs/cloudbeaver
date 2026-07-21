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
package org.dmp.db.krb5.delegation;

import org.jkiss.code.NotNull;
import org.jkiss.code.Nullable;
import org.jkiss.dbeaver.DBException;

import javax.security.auth.Subject;
import javax.security.auth.callback.Callback;
import javax.security.auth.callback.CallbackHandler;
import javax.security.auth.callback.NameCallback;
import javax.security.auth.callback.PasswordCallback;
import javax.security.auth.login.AppConfigurationEntry;
import javax.security.auth.login.Configuration;
import javax.security.auth.login.LoginContext;
import javax.security.auth.login.LoginException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * JAAS Kerberos login helper (Krb5LoginModule with an inline configuration, no external
 * jaas.conf needed). Produces the initiator Subject that {@link KerberosDelegation} needs
 * for S4U impersonation: log the delegation service account in here, then impersonate.
 *
 * The krb5.conf in effect is whatever {@code java.security.krb5.conf} points to at call
 * time (logins run with {@code refreshKrb5Config=true}, so a switched path is picked up
 * without restart).
 */
public final class KerberosJaasLogin {

    private static final String KRB5_LOGIN_MODULE = "com.sun.security.auth.module.Krb5LoginModule";

    private KerberosJaasLogin() {
    }

    /**
     * Logs in from a keytab and returns the authenticated Subject.
     *
     * @param principal   full principal name (user@REALM or service/host@REALM)
     * @param keytabPath  path to the keytab holding this principal's keys
     * @param isInitiator true for a credential that initiates contexts (TGT is obtained),
     *                    false for a pure acceptor
     * @param debug       enable Krb5LoginModule debug tracing
     */
    @NotNull
    public static Subject loginFromKeytab(
        @NotNull String principal,
        @NotNull String keytabPath,
        boolean isInitiator,
        boolean debug
    ) throws DBException {
        return loginFromKeytab(principal, keytabPath, isInitiator, null, debug);
    }

    /**
     * Same, but accumulates principals/keys into the passed subject (for multi-SPN
     * acceptors); pass null to create a fresh one.
     */
    @NotNull
    public static Subject loginFromKeytab(
        @NotNull String principal,
        @NotNull String keytabPath,
        boolean isInitiator,
        @Nullable Subject existingSubject,
        boolean debug
    ) throws DBException {
        if (!Files.isReadable(Path.of(keytabPath))) {
            throw new DBException("Kerberos keytab is missing or not readable: " + keytabPath);
        }
        Map<String, String> options = new HashMap<>();
        options.put("useKeyTab", "true");
        options.put("keyTab", keytabPath);
        options.put("principal", principal);
        options.put("storeKey", "true");
        options.put("doNotPrompt", "true");
        options.put("isInitiator", String.valueOf(isInitiator));
        options.put("refreshKrb5Config", "true");
        return doLogin(principal, options, existingSubject, null, debug, "keytab");
    }

    /**
     * Logs in from a principal + password (no keytab; the TGT is obtained via AS-REQ, like
     * {@code kinit user}) and returns the authenticated Subject. Used for the delegation
     * service account whose credentials are stored on the connection.
     *
     * @param principal   full principal name (user@REALM)
     * @param password    the principal's password
     * @param isInitiator true for a credential that initiates contexts (obtains a TGT)
     * @param debug       enable Krb5LoginModule debug tracing
     */
    @NotNull
    public static Subject loginFromPassword(
        @NotNull String principal,
        @NotNull String password,
        boolean isInitiator,
        boolean debug
    ) throws DBException {
        Map<String, String> options = new HashMap<>();
        options.put("useKeyTab", "false");
        options.put("principal", principal);
        options.put("storeKey", "true");
        options.put("doNotPrompt", "false");
        options.put("isInitiator", String.valueOf(isInitiator));
        options.put("refreshKrb5Config", "true");
        CallbackHandler cbh = callbacks -> {
            for (Callback c : callbacks) {
                if (c instanceof NameCallback nc) {
                    nc.setName(principal);
                } else if (c instanceof PasswordCallback pc) {
                    pc.setPassword(password.toCharArray());
                }
            }
        };
        return doLogin(principal, options, null, cbh, debug, "password");
    }

    @NotNull
    private static Subject doLogin(
        @NotNull String principal,
        @NotNull Map<String, String> options,
        @Nullable Subject existingSubject,
        @Nullable CallbackHandler cbh,
        boolean debug,
        @NotNull String mode
    ) throws DBException {
        if (debug) {
            options.put("debug", "true");
        }
        Configuration jaasConfig = new Configuration() {
            @Override
            public AppConfigurationEntry[] getAppConfigurationEntry(String name) {
                return new AppConfigurationEntry[]{
                    new AppConfigurationEntry(
                        KRB5_LOGIN_MODULE,
                        AppConfigurationEntry.LoginModuleControlFlag.REQUIRED,
                        options
                    )
                };
            }
        };
        try {
            LoginContext lc = new LoginContext("cloudbeaver-kerberos", existingSubject, cbh, jaasConfig);
            lc.login();
            return lc.getSubject();
        } catch (LoginException e) {
            throw new DBException("Kerberos " + mode + " login failed for '" + principal + "': " + e.getMessage(), e);
        }
    }

    /**
     * Strips the realm part: user@REALM -> user.
     */
    @NotNull
    public static String shortName(@NotNull String principal) {
        int pos = principal.indexOf('@');
        return pos > 0 ? principal.substring(0, pos) : principal;
    }
}
