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

import io.cloudbeaver.DBWUserIdentity;
import io.cloudbeaver.DBWebException;
import io.cloudbeaver.auth.SMAuthProviderAssigner;
import io.cloudbeaver.auth.SMAuthProviderExternal;
import io.cloudbeaver.auth.SMAuthProviderFederated;
import io.cloudbeaver.auth.SMAutoAssign;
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
import org.jkiss.dbeaver.model.security.SMStandardMeta;
import org.jkiss.utils.CommonUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Kerberos/SPNEGO auth provider.
 * Federated: the auth dialog shows saved Kerberos configurations on the login form and the
 * standard federated flow opens {@code /sso/kerberos?authId=<attempt>} in a popup —
 * KerberosServletHandler runs the SPNEGO handshake there and completes the SM auth attempt.
 */
public class KerberosAuthProvider implements SMAuthProviderExternal<SMSession>, SMAuthProviderFederated, SMAuthProviderAssigner {

    private static final Log log = Log.getLog(KerberosAuthProvider.class);

    @NotNull
    @Override
    public String getSignInLink(@NotNull String id, @NotNull String origin) throws DBException {
        return normalizeOrigin(origin) + "/" + KerberosServletHandler.URI_PREFIX;
    }

    @NotNull
    @Override
    public String getCommonSignOutLink(
        @NotNull String providerId,
        @NotNull Map<String, Object> providerConfig,
        @NotNull String origin
    ) throws DBException {
        // No external identity-provider session to terminate — sign-out stays local
        return normalizeOrigin(origin) + "/";
    }

    @NotNull
    private static String normalizeOrigin(@NotNull String origin) {
        String result = origin.trim();
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    /**
     * Auto-assign CloudBeaver teams from the AD group SIDs carried in the ticket PAC.
     * The SIDs are put into the credentials by KerberosServletHandler. CloudBeaver matches
     * each SID against every team's {@code kerberos.group-sid} metaParameter and syncs the
     * user's team set (setUserTeams replaces the previous mapped set on each login).
     */
    @NotNull
    @Override
    public SMAutoAssign detectAutoAssignments(
        @NotNull DBRProgressMonitor monitor,
        @NotNull SMAuthProviderCustomConfiguration providerConfig,
        @NotNull Map<String, Object> authParameters
    ) throws DBException {
        SMAutoAssign autoAssign = new SMAutoAssign();
        List<String> groupSids = new ArrayList<>();
        Object groups = authParameters.get(KerberosConstants.CRED_GROUPS);
        if (groups instanceof List<?> list) {
            for (Object sid : list) {
                if (sid != null) {
                    String s = sid.toString();
                    groupSids.add(s);
                    autoAssign.addExternalTeamId(s);
                }
            }
        }
        // Derive the auth role from group membership (SID=role config, first match wins).
        String role = KerberosSettings.resolveRoleForGroups(providerConfig, groupSids);
        if (!CommonUtils.isEmpty(role)) {
            autoAssign.setAuthRole(role);
            autoAssign.setAuthRoleAssignReason("Kerberos group -> role mapping");
        }
        return autoAssign;
    }

    @Nullable
    @Override
    public String getExternalTeamIdMetadataFieldName() {
        return KerberosConstants.META_GROUP_SID;
    }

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
        String fullName = CommonUtils.toString(authParameters.get(KerberosConstants.CRED_FULLNAME), null);
        // Display name and First name come from the ticket PAC full name (if the AD account
        // has a displayName set); otherwise fall back to the login.
        String displayName = CommonUtils.isEmpty(fullName) ? userName : fullName;
        Map<String, String> meta = new java.util.LinkedHashMap<>();
        if (!CommonUtils.isEmpty(fullName)) {
            meta.put(SMStandardMeta.META_FIRST_NAME, fullName);
        }
        return new DBWUserIdentity(userName, displayName, meta);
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
