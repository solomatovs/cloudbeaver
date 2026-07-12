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
        String accountPrincipal = KerberosSettings.getAccountPrincipal();
        String serviceKeytab = KerberosSettings.getServiceKeytab();
        if (CommonUtils.isEmpty(accountPrincipal) || CommonUtils.isEmpty(serviceKeytab)) {
            throw new DBException("Kerberos delegation is not configured: set CB_KRB_ACCOUNT/CB_KRB_KEYTAB "
                + "(or the provider configuration)");
        }
        String userPrincipal = KerberosSettings.toUserPrincipal(userId);
        log.debug("Kerberos provideAuthParameters: session userId='" + userId + "' -> impersonate '"
            + userPrincipal + "' via account '" + accountPrincipal + "' for '" + dataSourceContainer.getName() + "'");
        Subject delegated = KerberosDelegation.impersonate(accountPrincipal, serviceKeytab, userPrincipal);
        // Hand the delegated identity to the auth model via the connect thread — DBeaver
        // copies the configuration between stages and drops transient runtime attributes.
        KerberosDelegationContext.put(dataSourceContainer.getId(),
            new KerberosDelegationContext.Delegation(delegated, userPrincipal));
        log.debug("Kerberos: prepared delegated credentials for '" + userPrincipal
            + "' -> connection '" + dataSourceContainer.getName() + "'");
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
