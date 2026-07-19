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
package org.dmp.service.rp.sso;

import io.cloudbeaver.DBWebException;
import io.cloudbeaver.model.WebAsyncTaskInfo;
import io.cloudbeaver.model.session.WebSession;
import io.cloudbeaver.registry.WebAuthProviderDescriptor;
import io.cloudbeaver.registry.WebAuthProviderRegistry;
import io.cloudbeaver.server.CBApplication;
import io.cloudbeaver.service.auth.WebAsyncAuthJob;
import io.cloudbeaver.service.auth.WebAsyncAuthStatus;
import io.cloudbeaver.service.auth.WebAsyncAuthTimeoutJob;
import io.cloudbeaver.utils.ServletAppUtils;
import jakarta.servlet.http.HttpServletRequest;
import org.jkiss.code.NotNull;
import org.jkiss.code.Nullable;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.auth.SMAuthInfo;
import org.jkiss.dbeaver.model.auth.SMAuthStatus;
import org.jkiss.dbeaver.model.security.SMConstants;
import org.jkiss.dbeaver.model.security.SMController;
import org.jkiss.dbeaver.model.security.exception.SMTooManySessionsException;
import org.jkiss.utils.CommonUtils;

import java.util.HashMap;
import java.util.Map;

/**
 * Ported from the upstream CE {@code WebServiceAuthImpl.federatedLogin} +
 * {@code initiateAuthentication} (io.cloudbeaver.service.auth.impl — the package is not
 * exported, so delegation/inheritance is impossible) with ONE behavioral change: the
 * "trusted providers are not allowed via GQL API" guard does not fire for providers that
 * are also FEDERATED — the fork's reverseProxy (org.dmp.service.rp.sso) is both.
 *
 * Safe because the federated branch of SM authenticate() never consumes client
 * credentials for login: without USER_ORIGIN it throws, with it it only creates an
 * IN_PROGRESS attempt whose completion happens server-side (RpSsoServletHandler) from
 * the proxy-injected headers. Plain trusted (non-federated) providers stay blocked, and
 * the sync {@code authLogin} field keeps the untouched upstream guard.
 *
 * On upstream merge: diff this against WebServiceAuthImpl and re-port if the flow changed.
 */
public class DmpRpAuthServiceImpl implements DmpRpAuthService {

    private static final Log log = Log.getLog(DmpRpAuthServiceImpl.class);
    private static final long DEFAULT_TIMEOUT_MILLISECONDS = 5 * 60 * 1000;

    @Override
    @NotNull
    public WebAsyncAuthStatus federatedLogin(
        @NotNull HttpServletRequest httpRequest,
        @NotNull WebSession inputWebSession,
        @NotNull String providerId,
        @Nullable String providerConfigurationId,
        boolean linkWithActiveUser,
        boolean forceSessionsLogout
    ) throws DBWebException {
        WebSession webSession = inputWebSession;
        if (inputWebSession.getUser() == null) {
            // Rotate anonymous web sessions during login attempts to prevent session fixation attacks.
            webSession = CBApplication.getInstance().getSessionManager()
                .rotateSession(httpRequest, inputWebSession);
        }

        WebAuthProviderDescriptor providerDescriptor = WebAuthProviderRegistry.getInstance().getAuthProvider(providerId);
        if (providerDescriptor == null) {
            throw new DBWebException("Provider '" + providerId + "' not found");
        }
        if (!providerDescriptor.isFederated()) {
            throw new DBWebException("Provider '" + providerId + "' is not federated");
        }
        try {
            Map<String, Object> authParameters = new HashMap<>();
            authParameters.put(SMConstants.USER_ORIGIN, ServletAppUtils.getOriginFromRequest(httpRequest));

            var smAuthInfo = initiateAuthentication(webSession, providerId, providerConfigurationId, authParameters, forceSessionsLogout);
            if (smAuthInfo.getAuthStatus() != SMAuthStatus.IN_PROGRESS) {
                throw new DBWebException("Unexpected auth status: " + smAuthInfo.getAuthStatus());
            }
            if (CommonUtils.isEmpty(smAuthInfo.getRedirectUrl())) {
                throw new DBWebException("Missing redirect URL");
            }
            WebAsyncAuthJob job = new WebAsyncAuthJob(
                providerId + " authentication job",
                smAuthInfo.getAuthAttemptId(),
                linkWithActiveUser
            );
            WebAsyncTaskInfo authTask = webSession.createAsyncTask(providerId + " authentication");
            authTask.setRunning(true);
            authTask.setJob(job);
            new WebAsyncAuthTimeoutJob(webSession, authTask, job).schedule(DEFAULT_TIMEOUT_MILLISECONDS);
            return new WebAsyncAuthStatus(smAuthInfo.getRedirectUrl(), authTask);
        } catch (SMTooManySessionsException e) {
            throw new DBWebException("User authentication failed", e.getErrorType(), e);
        } catch (Exception e) {
            throw new DBWebException("User authentication failed", e);
        }
    }

    private static SMAuthInfo initiateAuthentication(
        @NotNull WebSession webSession,
        @NotNull String providerId,
        @Nullable String providerConfigurationId,
        @Nullable Map<String, Object> authParameters,
        boolean forceSessionsLogout
    ) throws DBException {
        if (CommonUtils.isEmpty(providerId)) {
            throw new DBWebException("Missing auth provider parameter");
        }
        WebAuthProviderDescriptor authProviderDescriptor = WebAuthProviderRegistry.getInstance()
            .getAuthProvider(providerId);
        // Upstream blocks every trusted provider here; this port keeps the guard for
        // plain trusted providers but lets trusted+federated ones start the async flow.
        if (authProviderDescriptor.isTrusted() && !authProviderDescriptor.isFederated()) {
            throw new DBWebException(authProviderDescriptor.getLabel() + " not allowed for authorization via GQL API");
        }

        SMController securityController = webSession.getSecurityController();
        String currentSmSessionId = (webSession.getUser() == null || CBApplication.getInstance().isConfigurationMode())
            ? null
            : webSession.getUserContext().getSmSessionId();
        return securityController.authenticate(
            webSession.getSessionId(),
            currentSmSessionId,
            webSession.getSessionParameters(),
            WebSession.CB_SESSION_TYPE,
            providerId,
            providerConfigurationId,
            authParameters,
            forceSessionsLogout
        );
    }
}
