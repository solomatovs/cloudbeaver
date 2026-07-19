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

import io.cloudbeaver.auth.provider.rp.RPAuthProvider;
import io.cloudbeaver.model.session.WebSession;
import io.cloudbeaver.server.CBApplication;
import io.cloudbeaver.service.DBWServletHandler;
import io.cloudbeaver.utils.ServletAppUtils;
import jakarta.servlet.Servlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jkiss.code.NotNull;
import org.jkiss.code.Nullable;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.auth.SMAuthConfigurationReference;
import org.jkiss.dbeaver.model.auth.SMAuthInfo;
import org.jkiss.dbeaver.model.auth.SMAuthStatus;
import org.jkiss.dbeaver.model.auth.SMAuthenticationManager;
import org.jkiss.dbeaver.model.security.SMAdminController;
import org.jkiss.dbeaver.model.security.SMAuthProviderCustomConfiguration;
import org.jkiss.dbeaver.model.security.SMController;
import org.jkiss.dbeaver.model.security.SMStandardMeta;
import org.jkiss.utils.CommonUtils;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Federated sign-in endpoint for the reverse proxy provider: GET /sso/rp?authId=...
 *
 * The reverse proxy must protect exactly this path with its own authentication
 * (auth_gss, auth_basic, oauth2-proxy — whatever) and inject the configured
 * user/team/role headers into the proxied request; everything else of the app stays
 * unauthenticated at the proxy level. The handler reads the headers and completes
 * the SM auth attempt started by the login dialog — the opener window polls the
 * attempt and closes the popup. Cross-origin deployments (signin endpoint on a
 * separate vhost) work too: completion is keyed by authId, not by session cookie.
 *
 * Header names and the team delimiter come from the same provider configuration
 * parameters the CE trusted flow uses (RPSessionHandler), teams carry CloudBeaver
 * team ids directly — semantics identical to the transparent proxy login.
 */
public class RpSsoServletHandler implements DBWServletHandler {

    public static final String URI_PREFIX = "sso/rp";

    private static final Log log = Log.getLog(RpSsoServletHandler.class);

    private static final String PARAM_USER = "user-header";
    private static final String PARAM_TEAM = "team-header";
    private static final String PARAM_ROLE_NAME = "role-header";
    private static final String PARAM_FIRST_NAME = "first-name-header";
    private static final String PARAM_LAST_NAME = "last-name-header";
    private static final String PARAM_FULL_NAME = "full-name-header";
    private static final String PARAM_TEAM_DELIMITER = "team-delimiter";
    private static final String PARAM_LOGOUT_URL = "logout-url";
    private static final String DEFAULT_TEAM_DELIMITER = "\\|";

    @Override
    public boolean handleRequest(Servlet servlet, HttpServletRequest request, HttpServletResponse response)
        throws DBException, IOException {
        if (!isEndpoint(request)) {
            return false;
        }
        CBApplication<?> application = CBApplication.getInstance();
        if (application.isConfigurationMode()) {
            response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE, "Server is in configuration mode");
            return true;
        }
        if (!application.getAppConfiguration().isAuthProviderEnabled(RPAuthProvider.AUTH_PROVIDER)) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "Reverse proxy auth provider is not enabled");
            return true;
        }

        String authId = request.getParameter("authId");
        if (CommonUtils.isEmpty(authId)) {
            // Direct navigation makes no sense here — the endpoint exists to complete
            // a login-dialog attempt. Send the user back to the application.
            response.sendRedirect(appRootUri());
            return true;
        }

        WebSession webSession = application.getSessionManager().getWebSession(request, response, true);
        SMController securityController = webSession.getSecurityController();
        if (!(securityController instanceof SMAuthenticationManager authManager)) {
            throw new DBException("Security controller does not support federated auth completion");
        }
        try {
            SMAuthInfo attempt = securityController.getAuthStatus(authId);
            SMAuthConfigurationReference reference = attempt.getAuthData().keySet().stream()
                .filter(r -> RPAuthProvider.AUTH_PROVIDER.equals(r.getAuthProviderId()))
                .findFirst()
                .orElseThrow(() -> new DBException("Reverse proxy reference not found in auth attempt " + authId));

            Map<String, Object> parameters = readConfigurationParameters(reference.getAuthProviderConfigurationId());

            String userName = request.getHeader(resolveParam(parameters.get(PARAM_USER), RPAuthProvider.X_USER));
            if (CommonUtils.isEmpty(userName)) {
                throw new DBException("Reverse proxy did not provide the user header — "
                    + "check that the proxy authenticates this endpoint and injects the headers");
            }
            String teams = request.getHeader(resolveParam(parameters.get(PARAM_TEAM), RPAuthProvider.X_TEAM));
            String role = request.getHeader(resolveParam(parameters.get(PARAM_ROLE_NAME), RPAuthProvider.X_ROLE_TE));
            String firstName = request.getHeader(resolveParam(parameters.get(PARAM_FIRST_NAME), RPAuthProvider.X_FIRST_NAME));
            String lastName = request.getHeader(resolveParam(parameters.get(PARAM_LAST_NAME), RPAuthProvider.X_LAST_NAME));
            String fullName = request.getHeader(resolveParam(parameters.get(PARAM_FULL_NAME), RPAuthProvider.X_FULL_NAME));

            Map<String, Object> credentials = new HashMap<>();
            credentials.put("user", userName);
            if (!CommonUtils.isEmpty(firstName)) {
                credentials.put(SMStandardMeta.META_FIRST_NAME, firstName);
            }
            if (!CommonUtils.isEmpty(lastName)) {
                credentials.put(SMStandardMeta.META_LAST_NAME, lastName);
            }
            if (!CommonUtils.isEmpty(fullName)) {
                credentials.put("fullName", fullName);
            }
            String logoutUrl = CommonUtils.toString(parameters.get(PARAM_LOGOUT_URL), null);
            if (!CommonUtils.isEmpty(logoutUrl)) {
                credentials.put("logoutUrl", logoutUrl);
            }
            if (!CommonUtils.isEmpty(role)) {
                // Lands in the token through DmpReverseProxyAuthProvider.detectAutoAssignments
                credentials.put(DmpReverseProxyAuthProvider.CRED_AUTH_ROLE, role);
            }

            authManager.updateAuthStatus(authId, SMAuthStatus.IN_PROGRESS, Map.of(reference, credentials), null, null);
            SMAuthInfo finished = authManager.finishAuthentication(authId);

            applyProxyTeams(securityController, finished, teams, parameters);

            log.debug("Reverse proxy federated login completed: '" + userName + "' (attempt " + authId + ")");
            sendPopupFinishPage(response, null);
        } catch (DBException | RuntimeException e) {
            log.warn("Reverse proxy federated login failed for attempt " + authId, e);
            try {
                authManager.updateAuthStatus(authId, SMAuthStatus.ERROR, Map.of(),
                    "Reverse proxy authentication failed: " + e.getMessage(), null);
            } catch (Exception statusError) {
                log.debug("Cannot mark auth attempt as failed: " + statusError.getMessage());
            }
            sendPopupFinishPage(response, e.getMessage());
        }
        return true;
    }

    /**
     * Mirror of the CE trusted flow team assignment (CBEmbeddedSecurityController honors
     * SESSION_PARAM_TRUSTED_USER_TEAMS only for session parameters captured at attempt
     * creation — before the proxy authenticated the popup — so the header is applied here,
     * with the same "header present -> replace team set" semantics and direct team ids).
     */
    private static void applyProxyTeams(
        @NotNull SMController securityController,
        @NotNull SMAuthInfo finished,
        @Nullable String teams,
        @NotNull Map<String, Object> parameters
    ) {
        if (teams == null) {
            return;
        }
        String userId = finished.getAuthPermissions() == null ? null : finished.getAuthPermissions().getUserId();
        if (CommonUtils.isEmpty(userId)) {
            log.warn("Reverse proxy team header present but user id is unknown — teams not applied");
            return;
        }
        if (!(securityController instanceof SMAdminController adminController)) {
            log.warn("Security controller does not support team management — proxy teams not applied");
            return;
        }
        String delimiter = resolveParam(parameters.get(PARAM_TEAM_DELIMITER), DEFAULT_TEAM_DELIMITER);
        List<String> userTeams = teams.isEmpty() ? List.of() : List.of(teams.split(delimiter));
        try {
            adminController.setUserTeams(userId, userTeams.toArray(String[]::new), userId);
            log.debug("Reverse proxy teams applied for '" + userId + "': " + userTeams);
        } catch (DBException e) {
            log.warn("Failed to apply reverse proxy teams for '" + userId + "'", e);
        }
    }

    @NotNull
    private static Map<String, Object> readConfigurationParameters(@Nullable String configurationId) {
        if (configurationId == null) {
            return Map.of();
        }
        try {
            SMAuthProviderCustomConfiguration configuration =
                ServletAppUtils.getAuthApplication().getAuthConfiguration().getAuthProviderConfiguration(configurationId);
            return configuration == null ? Map.of() : configuration.getParameters();
        } catch (Exception e) {
            log.debug("Cannot read reverse proxy provider configuration '" + configurationId + "': " + e.getMessage());
            return Map.of();
        }
    }

    private static String resolveParam(@Nullable Object value, @NotNull String defaultValue) {
        if (value != null && !value.toString().isEmpty()) {
            return value.toString();
        }
        return defaultValue;
    }

    private static void sendPopupFinishPage(@NotNull HttpServletResponse response, @Nullable String error) throws IOException {
        response.setContentType("text/html;charset=UTF-8");
        String body = error == null
            ? "<p>Sign-in complete. You can close this window.</p>"
            : "<p>Sign-in failed: " + CommonUtils.escapeHtml(error) + "</p>";
        response.getWriter().println(
            "<!doctype html><meta charset=\"utf-8\"><title>Reverse proxy sign-in</title>"
                + body
                + "<script>setTimeout(function(){window.close();},1500);</script>");
    }

    /** See KerberosServletHandler#appRootUri for why this must not produce "//". */
    @NotNull
    private static String appRootUri() {
        String root = ServletAppUtils.removeSideSlashes(
            CommonUtils.notEmpty(ServletAppUtils.getServletApplication().getRootURI()));
        return root.isEmpty() ? "/" : "/" + root + "/";
    }

    private static boolean isEndpoint(@NotNull HttpServletRequest request) {
        // DefaultServlet mapped at "/" delivers the path via servletPath or pathInfo
        // depending on the container; accept either.
        String servletPath = ServletAppUtils.removeSideSlashes(CommonUtils.notEmpty(request.getServletPath()));
        String pathInfo = ServletAppUtils.removeSideSlashes(CommonUtils.notEmpty(request.getPathInfo()));
        return URI_PREFIX.equals(servletPath) || URI_PREFIX.equals(pathInfo);
    }
}
