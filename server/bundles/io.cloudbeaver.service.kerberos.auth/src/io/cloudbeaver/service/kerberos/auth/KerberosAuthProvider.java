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

import io.cloudbeaver.DBWUserIdentity;
import io.cloudbeaver.DBWebException;
import io.cloudbeaver.auth.SMAuthProviderExternal;
import io.cloudbeaver.model.session.WebSession;
import io.cloudbeaver.model.user.WebUser;
import org.jkiss.code.NotNull;
import org.jkiss.code.Nullable;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBPObject;
import org.jkiss.dbeaver.model.auth.SMSession;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.security.SMAuthProviderCustomConfiguration;
import org.jkiss.dbeaver.model.security.SMController;
import org.jkiss.utils.CommonUtils;

import java.util.Map;

/**
 * Kerberos/SPNEGO auth provider.
 * NOTE: deliberately NOT SMAuthProviderFederated. Implementing that interface would
 * switch the security controller to the async redirect-based federated flow (SAML/OAuth
 * style, with an auth-attempt id completed by a callback), which is incompatible with our
 * direct in-process SPNEGO. The web login is driven by KerberosServletHandler
 * (GET /sso/kerberos), which authenticates the session directly.
 */
public class KerberosAuthProvider implements SMAuthProviderExternal<SMSession> {

    private static final Log log = Log.getLog(KerberosAuthProvider.class);

    @NotNull
    @Override
    public String validateLocalAuth(
        @NotNull DBRProgressMonitor monitor,
        @NotNull SMController securityController,
        @NotNull SMAuthProviderCustomConfiguration providerConfig,
        @NotNull Map<String, Object> userCredentials,
        @Nullable String activeUserId
    ) throws DBException {
        String userName = extractUserName(userCredentials);
        return activeUserId == null ? userName : activeUserId;
    }

    @NotNull
    @Override
    public DBWUserIdentity getUserIdentity(
        @NotNull DBRProgressMonitor monitor,
        @Nullable SMAuthProviderCustomConfiguration customConfiguration,
        @NotNull Map<String, Object> authParameters
    ) throws DBException {
        String userName = extractUserName(authParameters);
        return new DBWUserIdentity(userName, userName);
    }

    @Nullable
    @Override
    public DBPObject getUserDetails(
        @NotNull DBRProgressMonitor monitor,
        @NotNull WebSession webSession,
        @NotNull SMSession session,
        @NotNull WebUser user,
        boolean selfIdentity
    ) throws DBException {
        return null;
    }

    @Override
    public SMSession openSession(
        @NotNull DBRProgressMonitor monitor,
        @NotNull SMSession mainSession,
        @Nullable SMAuthProviderCustomConfiguration customConfiguration,
        @NotNull Map<String, Object> userCredentials
    ) throws DBException {
        return new KerberosAuthSession(mainSession, extractUserName(userCredentials));
    }

    @Override
    public void closeSession(@NotNull SMSession mainSession, SMSession session) throws DBException {
    }

    @Override
    public void refreshSession(
        @NotNull DBRProgressMonitor monitor,
        @NotNull SMSession mainSession,
        SMSession session
    ) throws DBException {
    }

    @NotNull
    private static String extractUserName(@NotNull Map<String, Object> credentials) throws DBException {
        String userName = CommonUtils.toString(credentials.get(KerberosConstants.CRED_USER), null);
        if (CommonUtils.isEmpty(userName)) {
            throw new DBWebException("Kerberos user name not specified");
        }
        return userName;
    }
}
