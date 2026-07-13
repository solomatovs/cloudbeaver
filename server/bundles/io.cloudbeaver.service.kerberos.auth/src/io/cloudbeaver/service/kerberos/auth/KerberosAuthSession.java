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

import io.cloudbeaver.service.kerberos.auth.model.KerberosAuthModel;
import org.jkiss.code.NotNull;
import org.jkiss.code.Nullable;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.access.DBACredentialsProvider;
import org.jkiss.dbeaver.model.auth.SMAuthSpace;
import org.jkiss.dbeaver.model.auth.SMSession;
import org.jkiss.dbeaver.model.auth.SMSessionContext;
import org.jkiss.dbeaver.model.auth.SMSessionPrincipal;
import org.jkiss.dbeaver.model.connection.DBPConnectionConfiguration;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.utils.CommonUtils;

import javax.security.auth.Subject;
import java.time.LocalDateTime;

/**
 * Auth session bound to a Kerberos-authenticated user.
 * Implements {@link DBACredentialsProvider}: on every DB connect,
 * {@link #provideAuthParameters} performs S4U2self (impersonate the logged-in user with the
 * service credential) and stashes a delegated Subject into the connection configuration.
 * {@link KerberosAuthModel} opens the JDBC connection under it, so the DB sees the user
 * (S4U2proxy happens inside the driver's GSSAPI init to the DB SPN).
 */
public class KerberosAuthSession implements SMSession, DBACredentialsProvider {

    public static final String AUTH_CONTEXT_TYPE = "kerberos";

    private static final SMAuthSpace KERBEROS_AUTH_SPACE = new SMAuthSpace() {
    };
    private static final Log log = Log.getLog(KerberosAuthSession.class);

    private final SMSession webSession;
    private final String userId;

    public KerberosAuthSession(SMSession webSession, String userId) {
        this.webSession = webSession;
        this.userId = userId;
    }

    public String getUserId() {
        return userId;
    }

    @Override
    public boolean provideAuthParameters(
        @NotNull DBRProgressMonitor monitor,
        @NotNull DBPDataSourceContainer dataSourceContainer,
        @NotNull DBPConnectionConfiguration configuration
    ) throws DBException {
        // Only act for connections using the Kerberos auth model
        if (!KerberosAuthModel.ID.equals(configuration.getAuthModelId())) {
            return true;
        }
        // Start each connect from a clean slate so a prior attempt's delegated subject or
        // failure marker never leaks into this one.
        KerberosDelegationContext.clear(dataSourceContainer.getId());
        // Delegation is opt-in per connection. When off, the auth model logs in directly as
        // the configured account (fixed-principal); nothing to prepare here.
        if (!CommonUtils.getBoolean(configuration.getAuthProperty(KerberosAuthModel.PROP_DELEGATE), true)) {
            return true;
        }
        // Delegation config lives on the connection: the service account principal + password.
        // The service account must be trusted for constrained delegation in AD. We log in as
        // it (by password, no keytab) and S4U-impersonate the logged-in web user.
        String servicePrincipal = configuration.getUserName();
        String servicePassword = configuration.getUserPassword();
        if (CommonUtils.isEmpty(servicePrincipal) || CommonUtils.isEmpty(servicePassword)) {
            // Not configured for delegation on this connection — let the auth model decide
            // (fixed-principal or a clear "not specified" error).
            return true;
        }
        String userPrincipal = KerberosSettings.toUserPrincipal(userId);
        log.debug("Kerberos provideAuthParameters: session userId='" + userId + "' -> impersonate '"
            + userPrincipal + "' via service account '" + servicePrincipal
            + "' for '" + dataSourceContainer.getName() + "'");
        // Note: WebSession.provideAuthParameters swallows DBExceptions (logs + session error,
        // then returns true), so throwing here would be masked and the connect would fall
        // through to a confusing downstream error. Instead we record the failure in the
        // delegation context and let KerberosAuthModel.initAuthentication surface it clearly.
        try {
            Subject serviceSubject = KerberosLogin.loginFromPassword(servicePrincipal, servicePassword, true);
            Subject delegated = KerberosDelegation.impersonate(serviceSubject, userPrincipal);
            KerberosDelegationContext.put(dataSourceContainer.getId(),
                new KerberosDelegationContext.Delegation(delegated, userPrincipal));
            log.debug("Kerberos: prepared delegated credentials for '" + userPrincipal
                + "' -> connection '" + dataSourceContainer.getName() + "'");
        } catch (DBException e) {
            log.debug("Kerberos delegation failed for '" + userPrincipal + "' via '" + servicePrincipal
                + "': " + e.getMessage());
            KerberosDelegationContext.put(dataSourceContainer.getId(),
                KerberosDelegationContext.Delegation.failed(servicePrincipal, e.getMessage()));
        }
        return true;
    }

    @NotNull
    @Override
    public String getAuthContextType() {
        return AUTH_CONTEXT_TYPE;
    }

    @NotNull
    @Override
    public SMAuthSpace getSessionSpace() {
        return KERBEROS_AUTH_SPACE;
    }

    @NotNull
    @Override
    public SMSessionContext getSessionContext() {
        return webSession.getSessionContext();
    }

    @Nullable
    @Override
    public SMSessionPrincipal getSessionPrincipal() {
        return webSession.getSessionPrincipal();
    }

    @NotNull
    @Override
    public String getSessionId() {
        return webSession.getSessionId();
    }

    @NotNull
    @Override
    public LocalDateTime getSessionStart() {
        return webSession.getSessionStart();
    }

    @Override
    public void close() {
    }
}
