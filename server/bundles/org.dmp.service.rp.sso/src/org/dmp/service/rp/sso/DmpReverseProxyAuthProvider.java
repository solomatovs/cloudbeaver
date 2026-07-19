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

import io.cloudbeaver.auth.SMAuthProviderAssigner;
import io.cloudbeaver.auth.SMAuthProviderFederated;
import io.cloudbeaver.auth.SMAutoAssign;
import io.cloudbeaver.auth.provider.rp.RPAuthProvider;
import io.cloudbeaver.utils.ServletAppUtils;
import org.jkiss.code.NotNull;
import org.jkiss.code.Nullable;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.security.SMAuthProviderCustomConfiguration;
import org.jkiss.utils.CommonUtils;

import java.util.Map;

/**
 * The CE reverseProxy provider upgraded to federated: registered via
 * {@code <authProvider extended="reverseProxy">}, so the provider keeps its CE id,
 * configurations and admin UI, but the login dialog now shows it as its own tab with
 * a "Sign in" button. The button opens {@link #getSignInLink} in a popup — a URL the
 * reverse proxy protects with its own authentication and decorates with the user/team
 * headers; {@link RpSsoServletHandler} turns those headers into a completed auth attempt.
 *
 * The CE transparent flow (trusted auto-login on openSession when the main entry
 * carries the headers — see RPSessionHandler) keeps working unchanged.
 */
public class DmpReverseProxyAuthProvider extends RPAuthProvider implements SMAuthProviderFederated, SMAuthProviderAssigner {

    private static final Log log = Log.getLog(DmpReverseProxyAuthProvider.class);

    /** Optional configuration parameter: external signin endpoint (separate vhost deployments). */
    public static final String PARAM_SIGNIN_URL = "signin-url";

    /**
     * Credential key the servlet uses to pass the proxy role header value into the attempt;
     * consumed by {@link #detectAutoAssignments} so the role lands in the minted token.
     * The transparent trusted flow never sets it (there the role travels in session
     * parameters) — for it detectAutoAssignments is a no-op.
     */
    public static final String CRED_AUTH_ROLE = "authRole";

    @NotNull
    @Override
    public String getSignInLink(@NotNull String id, @NotNull String origin) throws DBException {
        String external = null;
        try {
            SMAuthProviderCustomConfiguration configuration =
                ServletAppUtils.getAuthApplication().getAuthConfiguration().getAuthProviderConfiguration(id);
            if (configuration != null) {
                external = CommonUtils.toString(configuration.getParameters().get(PARAM_SIGNIN_URL), null);
            }
        } catch (Exception e) {
            log.debug("Cannot read reverse proxy provider configuration '" + id + "': " + e.getMessage());
        }
        if (!CommonUtils.isEmpty(external)) {
            return external;
        }
        return normalizeOrigin(origin) + "/" + RpSsoServletHandler.URI_PREFIX;
    }

    @NotNull
    @Override
    public SMAutoAssign detectAutoAssignments(
        @NotNull DBRProgressMonitor monitor,
        @NotNull SMAuthProviderCustomConfiguration providerConfig,
        @NotNull Map<String, Object> authParameters
    ) throws DBException {
        SMAutoAssign autoAssign = new SMAutoAssign();
        String role = CommonUtils.toString(authParameters.get(CRED_AUTH_ROLE), null);
        if (!CommonUtils.isEmpty(role)) {
            autoAssign.setAuthRole(role);
            autoAssign.setAuthRoleAssignReason("Reverse proxy role header");
        }
        return autoAssign;
    }

    @Nullable
    @Override
    public String getExternalTeamIdMetadataFieldName() {
        // Teams ARE assigned from the team header — see RpSsoServletHandler.applyProxyTeams,
        // which reads team-header/team-delimiter and calls setUserTeams exactly like the CE
        // trusted flow: the header carries CloudBeaver team ids directly. What null disables
        // is only the OPTIONAL metadata-matching layer (kerberos-style "external group id ->
        // team whose meta field equals it"), which reverseProxy semantics do not use.
        return null;
    }

    @NotNull
    private static String normalizeOrigin(@NotNull String origin) {
        String result = origin.trim();
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
