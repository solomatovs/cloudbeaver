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

import io.cloudbeaver.model.session.WebSession;
import io.cloudbeaver.server.CBApplication;
import io.cloudbeaver.service.DBWSessionHandler;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;

import java.io.IOException;

/**
 * Opportunistic SPNEGO for the GraphQL openSession call.
 * This runs for EVERY user on EVERY openSession and its return value is ignored
 * (see WebServiceCore.openSession) — so it must NEVER issue a 401 challenge. It only
 * authenticates when the client already volunteered an "Authorization: Negotiate"
 * header (curl --negotiate, a browser with trusted-uris). Everyone else falls through
 * to normal login untouched. The guaranteed login path is /sso/kerberos
 * (KerberosServletHandler), which owns the challenge.
 */
public class KerberosSessionHandler implements DBWSessionHandler {

    private static final String NEGOTIATE = "Negotiate";
    private static final Log log = Log.getLog(KerberosSessionHandler.class);

    private final KerberosServletHandler acceptor = new KerberosServletHandler();

    @Override
    public boolean handleSessionOpen(WebSession webSession, HttpServletRequest request, HttpServletResponse response)
        throws DBException, IOException {
        CBApplication<?> application = CBApplication.getInstance();
        if (application.isConfigurationMode()
            || !application.getAppConfiguration().isAuthProviderEnabled(KerberosConstants.PROVIDER_ID)) {
            return false;
        }
        String authorization = request.getHeader("Authorization");
        if (authorization == null
            || !authorization.regionMatches(true, 0, NEGOTIATE + " ", 0, NEGOTIATE.length() + 1)) {
            // No spontaneous token -> do nothing, never challenge here
            return false;
        }
        if (webSession.getUser() != null) {
            return false;
        }
        try {
            acceptor.authenticateFromAuthorizationHeader(webSession, authorization);
        } catch (Exception e) {
            // Opportunistic path: log and let normal login proceed
            log.debug("Opportunistic SPNEGO authentication skipped: " + e.getMessage());
        }
        return false;
    }

    @Override
    public boolean handleSessionClose(WebSession webSession) throws DBException, IOException {
        return false;
    }
}
