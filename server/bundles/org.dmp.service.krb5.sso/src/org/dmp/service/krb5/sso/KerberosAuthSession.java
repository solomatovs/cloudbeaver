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
package org.dmp.service.krb5.sso;

import org.jkiss.code.NotNull;
import org.jkiss.code.Nullable;
import org.jkiss.dbeaver.model.auth.SMAuthSpace;
import org.jkiss.dbeaver.model.auth.SMSession;
import org.jkiss.dbeaver.model.auth.SMSessionContext;
import org.jkiss.dbeaver.model.auth.SMSessionPrincipal;

import java.time.LocalDateTime;

/**
 * Auth session bound to a Kerberos-authenticated user.
 *
 * Historical note: this class used to implement {@code DBACredentialsProvider} and perform
 * S4U delegation for the old kerberos_gssapi connection auth model on every DB connect.
 * The delegation core survives in {@code org.dmp.db.krb5.delegation}; the wiring design for
 * plugging it into the new connection auth models is in docs/dmp/kerberos-delegation/README.md.
 */
public class KerberosAuthSession implements SMSession {

    private static final SMAuthSpace KERBEROS_AUTH_SPACE = new SMAuthSpace() {
    };

    private final SMSession webSession;
    private final String userId;

    public KerberosAuthSession(SMSession webSession, String userId) {
        this.webSession = webSession;
        this.userId = userId;
    }

    public String getUserId() {
        return userId;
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
