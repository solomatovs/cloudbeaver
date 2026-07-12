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

import io.cloudbeaver.auth.SMAuthProviderExternal;
import io.cloudbeaver.model.session.WebSession;
import io.cloudbeaver.model.session.WebSessionAuthProcessor;
import io.cloudbeaver.model.user.WebUser;
import io.cloudbeaver.registry.WebAuthProviderDescriptor;
import io.cloudbeaver.registry.WebAuthProviderRegistry;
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
import org.jkiss.dbeaver.model.auth.SMAuthInfo;
import org.jkiss.dbeaver.model.security.SMAuthProviderCustomConfiguration;
import org.jkiss.dbeaver.model.security.SMController;
import org.jkiss.utils.CommonUtils;
import org.ietf.jgss.GSSContext;
import org.ietf.jgss.GSSCredential;
import org.ietf.jgss.GSSException;
import org.ietf.jgss.GSSManager;

import javax.security.auth.Subject;
import java.io.IOException;
import java.security.PrivilegedActionException;
import java.security.PrivilegedExceptionAction;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Dedicated SPNEGO/Negotiate endpoint: GET /sso/kerberos.
 * The 401 + WWW-Authenticate challenge lives ONLY here — session handlers run for
 * every user on every openSession and must never challenge (see the
 * kerberos-delegation dossier, 01-architecture §1b).
 */
public class KerberosServletHandler implements DBWServletHandler {

    public static final String URI_PREFIX = "sso/kerberos";

    private static final String NEGOTIATE = "Negotiate";
    private static final Log log = Log.getLog(KerberosServletHandler.class);

    private static final Object acceptorLock = new Object();
    private static Subject acceptorSubject;
    private static String acceptorKey; // spn+keytab the cached subject was built from

    @Override
    public boolean handleRequest(Servlet servlet, HttpServletRequest request, HttpServletResponse response)
        throws DBException, IOException {
        CBApplication<?> application = CBApplication.getInstance();
        if (!isEndpoint(request)) {
            // SSO-first: send an unauthenticated root navigation straight to the SPNEGO
            // endpoint so domain browsers log in without seeing the local form. Non-domain
            // users fall back via the "sign in locally" link on the challenge page or by
            // opening /?local (any query string bypasses this redirect).
            if (shouldRedirectRootToSso(application, request, response)) {
                response.sendRedirect(ssoEndpointUri() );
                return true;
            }
            return false;
        }
        if (application.isConfigurationMode()) {
            response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE, "Server is in configuration mode");
            return true;
        }
        if (!application.getAppConfiguration().isAuthProviderEnabled(KerberosConstants.PROVIDER_ID)) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "Kerberos auth provider is not enabled");
            return true;
        }

        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.regionMatches(true, 0, NEGOTIATE + " ", 0, NEGOTIATE.length() + 1)) {
            sendChallenge(response, null);
            return true;
        }

        byte[] inToken;
        try {
            inToken = Base64.getDecoder().decode(authorization.substring(NEGOTIATE.length() + 1).trim());
        } catch (IllegalArgumentException e) {
            sendChallenge(response, null);
            return true;
        }

        AcceptResult result;
        try {
            result = acceptToken(inToken);
        } catch (GSSException | PrivilegedActionException e) {
            log.warn("SPNEGO token accept failed", e);
            sendChallenge(response, null);
            return true;
        }

        if (!result.established) {
            // Kerberos SPNEGO normally completes in one leg; a continue token means
            // the client must come back — reply with it and keep no server state
            sendChallenge(response, result.outToken);
            return true;
        }

        String principal = result.principal;
        String userName = KerberosLogin.shortName(principal);
        log.debug("SPNEGO authentication established for '" + principal + "'");

        WebSession webSession = application.getSessionManager().getWebSession(request, response, true);
        // If the session is already logged in as a DIFFERENT user (stale session, or the
        // browser now presents another domain identity), log it out first so we switch
        // cleanly instead of account-linking the two identities.
        WebUser current = webSession.getUser();
        if (current != null && !userName.equals(current.getUserId())) {
            log.debug("Kerberos: switching session user '" + current.getUserId() + "' -> '" + userName + "'");
            try {
                webSession.resetUserState();
            } catch (DBException e) {
                log.warn("Failed to reset session before Kerberos user switch", e);
            }
        }
        authenticateWebSession(webSession, userName, principal, result.groupSids, result.fullName);

        // Mark this session's identity as freshly verified so the root auto-redirect does
        // not bounce it again for a short window (loop guard); after the TTL a full reload
        // re-verifies, which is how a changed Kerberos identity gets picked up.
        markIdentityVerified(response);
        if (result.outToken != null) {
            // mutual auth completion token
            response.setHeader("WWW-Authenticate", NEGOTIATE + " " + Base64.getEncoder().encodeToString(result.outToken));
        }
        response.sendRedirect(appRootUri());
        return true;
    }

    private static final String VERIFIED_COOKIE = "cb-krb-verified";

    private static void markIdentityVerified(@NotNull HttpServletResponse response) {
        int ttl = KerberosSettings.getSsoVerifyTtlSeconds();
        if (ttl <= 0) {
            return;
        }
        jakarta.servlet.http.Cookie cookie = new jakarta.servlet.http.Cookie(VERIFIED_COOKIE, "1");
        cookie.setPath("/");
        cookie.setMaxAge(ttl);
        cookie.setHttpOnly(true);
        response.addCookie(cookie);
    }

    private static boolean hasVerifiedCookie(@NotNull HttpServletRequest request) {
        jakarta.servlet.http.Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return false;
        }
        for (jakarta.servlet.http.Cookie c : cookies) {
            if (VERIFIED_COOKIE.equals(c.getName())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isKerberosAuthenticated(@NotNull WebSession webSession) {
        for (io.cloudbeaver.model.session.WebAuthInfo ai : webSession.getAllAuthInfo()) {
            if (KerberosConstants.PROVIDER_ID.equals(ai.getAuthProvider())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Absolute application-root path ("/" for a root deployment). Must NOT be built as
     * {@code getRootURI() + "/"} — getRootURI() already returns "/", so that yields "//",
     * which a browser treats as a protocol-relative URL and rejects (ERR_INVALID_REDIRECT).
     */
    @NotNull
    private static String appRootUri() {
        String root = ServletAppUtils.removeSideSlashes(
            CommonUtils.notEmpty(ServletAppUtils.getServletApplication().getRootURI()));
        return root.isEmpty() ? "/" : "/" + root + "/";
    }

    /**
     * Opportunistic path (used by {@link KerberosSessionHandler}): accept a complete
     * one-leg SPNEGO token from an Authorization header and authenticate the session.
     * Returns true if the GSS context established. Does not write to the response.
     */
    boolean authenticateFromAuthorizationHeader(@NotNull WebSession webSession, @NotNull String authorization)
        throws DBException, GSSException, PrivilegedActionException {
        if (!authorization.regionMatches(true, 0, NEGOTIATE + " ", 0, NEGOTIATE.length() + 1)) {
            return false;
        }
        byte[] inToken = Base64.getDecoder().decode(authorization.substring(NEGOTIATE.length() + 1).trim());
        AcceptResult result = acceptToken(inToken);
        if (!result.established) {
            return false;
        }
        authenticateWebSession(webSession, KerberosLogin.shortName(result.principal), result.principal, result.groupSids, result.fullName);
        return true;
    }

    private static boolean isEndpoint(@NotNull HttpServletRequest request) {
        // DefaultServlet mapped at "/" delivers the path via servletPath or pathInfo
        // depending on the container; accept either.
        String servletPath = ServletAppUtils.removeSideSlashes(CommonUtils.notEmpty(request.getServletPath()));
        String pathInfo = ServletAppUtils.removeSideSlashes(CommonUtils.notEmpty(request.getPathInfo()));
        return URI_PREFIX.equals(servletPath) || URI_PREFIX.equals(pathInfo);
    }

    @NotNull
    private static String ssoEndpointUri() {
        return appRootUri() + URI_PREFIX;
    }

    /**
     * True when a bare, unauthenticated root navigation should be bounced to the SPNEGO
     * endpoint. Gated tightly: only GET, only the SPA entry (root / index.html), only when
     * there is no query string (so /?local serves the local form), the provider is enabled,
     * the SSO redirect is turned on, and the session is not already authenticated.
     */
    private boolean shouldRedirectRootToSso(
        @NotNull CBApplication<?> application,
        @NotNull HttpServletRequest request,
        @NotNull HttpServletResponse response
    ) {
        if (!KerberosSettings.isSsoRedirectEnabled()) {
            return false;
        }
        if (!"GET".equalsIgnoreCase(request.getMethod()) || request.getQueryString() != null) {
            return false;
        }
        String path = ServletAppUtils.removeSideSlashes(CommonUtils.notEmpty(request.getServletPath()));
        boolean root = path.isEmpty() || "index.html".equals(path);
        if (!root) {
            return false;
        }
        if (application.isConfigurationMode()
            || !application.getAppConfiguration().isAuthProviderEnabled(KerberosConstants.PROVIDER_ID)) {
            return false;
        }
        try {
            WebSession webSession = application.getSessionManager().getWebSession(request, response, false);
            if (webSession == null || webSession.getUser() == null) {
                return true; // anonymous -> go to SPNEGO
            }
            // Authenticated. Never bounce a local (or other-provider) login to SPNEGO.
            if (!isKerberosAuthenticated(webSession)) {
                return false;
            }
            // Kerberos session: re-verify the identity on a fresh page load unless we just
            // did so (loop guard cookie). This catches a changed domain identity / stale
            // session; the servlet switches the user cleanly if the ticket differs.
            return !hasVerifiedCookie(request);
        } catch (Exception e) {
            log.debug("SSO redirect: cannot read web session, treating as anonymous: " + e.getMessage());
            return true;
        }
    }

    private void authenticateWebSession(
        @NotNull WebSession webSession,
        @NotNull String userName,
        @NotNull String principal,
        @NotNull java.util.List<String> groupSids,
        @Nullable String fullName
    ) throws DBException {
        WebAuthProviderDescriptor authProvider =
            WebAuthProviderRegistry.getInstance().getAuthProvider(KerberosConstants.PROVIDER_ID);
        if (authProvider == null) {
            throw new DBException("Auth provider " + KerberosConstants.PROVIDER_ID + " not found");
        }
        SMAuthProviderExternal<?> authProviderExternal = (SMAuthProviderExternal<?>) authProvider.getInstance();
        SMController securityController = webSession.getSecurityController();
        SMAuthProviderCustomConfiguration providerConfig = findProviderConfiguration();

        Map<String, Object> credentials = new HashMap<>();
        credentials.put(KerberosConstants.CRED_USER, userName);
        // Group SIDs from the ticket PAC -> team auto-assignment (SMAuthProviderAssigner).
        credentials.put(KerberosConstants.CRED_GROUPS, groupSids);
        // Full/display name from the PAC -> user identity (First name / display name).
        if (fullName != null) {
            credentials.put(KerberosConstants.CRED_FULLNAME, fullName);
        }
        try {
            Map<String, Object> userCredentials = authProviderExternal.authExternalUser(
                webSession.getProgressMonitor(), providerConfig, credentials);
            String currentSmSessionId = webSession.getUser() == null
                ? null
                : webSession.getUserContext().getSmSessionId();
            SMAuthInfo smAuthInfo = securityController.authenticate(
                webSession.getSessionId(),
                currentSmSessionId,
                webSession.getSessionParameters(),
                WebSession.CB_SESSION_TYPE,
                authProvider.getId(),
                providerConfig == null ? null : providerConfig.getId(),
                userCredentials,
                false);
            new WebSessionAuthProcessor(webSession, smAuthInfo, false).authenticateSession();
            log.debug("Kerberos web login: '" + userName + "' (principal " + principal + ")");
        } catch (DBException e) {
            throw e;
        } catch (Exception e) {
            throw new DBException("Kerberos session authentication failed", e);
        }
    }

    private static void sendChallenge(@NotNull HttpServletResponse response, @Nullable byte[] token) throws IOException {
        response.setHeader("WWW-Authenticate",
            token == null ? NEGOTIATE : NEGOTIATE + " " + Base64.getEncoder().encodeToString(token));
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("text/html;charset=UTF-8");
        // Domain browsers auto-answer the Negotiate challenge and never render this body.
        // Everyone else (non-domain / no ticket) sees the local-login fallback link.
        String localUrl = ServletAppUtils.removeSideSlashes(ServletAppUtils.getServletApplication().getRootURI())
            + "/?local=1";
        response.getWriter().println(
            "<!doctype html><meta charset=\"utf-8\"><title>Kerberos sign-in</title>"
                + "<p>Signing in with Kerberos…</p>"
                + "<p>If your browser is not domain-joined, <a href=\"" + localUrl + "\">sign in locally</a>.</p>");
    }

    private static final class AcceptResult {
        final boolean established;
        final String principal;
        final byte[] outToken;
        final java.util.List<String> groupSids;
        final String fullName;

        AcceptResult(boolean established, String principal, byte[] outToken) {
            this(established, principal, outToken, java.util.Collections.emptyList(), null);
        }

        AcceptResult(boolean established, String principal, byte[] outToken,
                     java.util.List<String> groupSids, String fullName) {
            this.established = established;
            this.principal = principal;
            this.outToken = outToken;
            this.groupSids = groupSids;
            this.fullName = fullName;
        }
    }

    @NotNull
    private AcceptResult acceptToken(@NotNull byte[] inToken)
        throws DBException, GSSException, PrivilegedActionException {
        Subject subject = getAcceptorSubject();
        return Subject.doAs(subject, (PrivilegedExceptionAction<AcceptResult>) () -> {
            GSSManager manager = GSSManager.getInstance();
            GSSCredential acceptorCred = manager.createCredential(
                null, GSSCredential.INDEFINITE_LIFETIME, (org.ietf.jgss.Oid[]) null, GSSCredential.ACCEPT_ONLY);
            GSSContext context = manager.createContext(acceptorCred);
            try {
                byte[] outToken = context.acceptSecContext(inToken, 0, inToken.length);
                if (!context.isEstablished()) {
                    return new AcceptResult(false, null, outToken);
                }
                KerberosPac.PacInfo pac = extractPacInfo(context);
                return new AcceptResult(true, context.getSrcName().toString(), outToken,
                    pac.groupSids, pac.fullName);
            } finally {
                context.dispose();
            }
        });
    }

    /**
     * Extract AD group SIDs and the account full name from the ticket PAC via the JGSS
     * authorization data. Never throws — this is best-effort; on any error returns empties.
     */
    @NotNull
    private static KerberosPac.PacInfo extractPacInfo(@NotNull GSSContext context) {
        try {
            if (!(context instanceof com.sun.security.jgss.ExtendedGSSContext extCtx)) {
                return KerberosPac.PacInfo.empty();
            }
            Object ad = extCtx.inquireSecContext(com.sun.security.jgss.InquireType.KRB5_GET_AUTHZ_DATA);
            if (!(ad instanceof com.sun.security.jgss.AuthorizationDataEntry[] entries)) {
                return KerberosPac.PacInfo.empty();
            }
            KerberosPac.PacInfo pac = KerberosPac.parse(entries);
            log.debug("Kerberos PAC groups: " + pac.groupSids + " fullName='" + pac.fullName + "'");
            return pac;
        } catch (Throwable e) {
            log.debug("Kerberos PAC extraction failed: " + e.getMessage());
            return KerberosPac.PacInfo.empty();
        }
    }

    /**
     * Acceptor settings: provider custom configuration first, env/system property
     * fallback (CB_KRB_SPN, CB_KRB_KEYTAB) for headless deployments.
     * CB_KRB_SPN may list several comma-separated SPNs — all go into one subject.
     */
    @NotNull
    private Subject getAcceptorSubject() throws DBException {
        String spn = KerberosSettings.getServicePrincipals();
        String keytab = KerberosSettings.getServiceKeytab();
        if (CommonUtils.isEmpty(spn) || CommonUtils.isEmpty(keytab)) {
            throw new DBException("Kerberos acceptor is not configured: set '"
                + KerberosConstants.PARAM_SERVICE_PRINCIPAL + "'/'" + KerberosConstants.PARAM_KEYTAB
                + "' in the provider configuration or CB_KRB_SPN/CB_KRB_KEYTAB env");
        }
        String key = spn + "|" + keytab;
        synchronized (acceptorLock) {
            if (acceptorSubject == null || !key.equals(acceptorKey)) {
                Subject subject = null;
                for (String principal : spn.split(",")) {
                    principal = principal.trim();
                    if (principal.isEmpty()) {
                        continue;
                    }
                    subject = KerberosLogin.loginFromKeytab(principal, keytab, false, subject);
                }
                if (subject == null) {
                    throw new DBException("No Kerberos acceptor principals configured");
                }
                acceptorSubject = subject;
                acceptorKey = key;
            }
            return acceptorSubject;
        }
    }

    @Nullable
    private static SMAuthProviderCustomConfiguration findProviderConfiguration() {
        try {
            return ServletAppUtils.getAuthApplication().getAuthConfiguration()
                .getAuthCustomConfigurations().stream()
                .filter(c -> KerberosConstants.PROVIDER_ID.equals(c.getProvider()))
                .findFirst()
                .orElse(null);
        } catch (Exception e) {
            log.debug("Cannot read kerberos provider configuration: " + e.getMessage());
            return null;
        }
    }
}
