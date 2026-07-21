/*
 * Copyright 2025 DBeaver Corp.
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
package org.dmp.db.krb5.delegation;

import org.jkiss.code.NotNull;
import org.jkiss.code.Nullable;

import javax.security.auth.Subject;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hands the delegated Kerberos identity from the credentials-provider stage
 * ({@code DBACredentialsProvider.provideAuthParameters} of a web auth session) to the
 * auth-model stage ({@code initAuthentication}) within one DB connect.
 *
 * DBeaver copies the connection configuration between these stages and does not carry
 * transient runtime attributes across the copies, so we cache the delegation keyed by
 * datasource id. A single connect opens several execution contexts (e.g. Main + Metadata),
 * each calling initAuthentication, so we must NOT drop the entry after the first read —
 * every context of the same connect needs the same delegated identity. The entry is
 * overwritten by the next connect's provideAuthParameters, so it never goes stale for the
 * web flow (which always runs provideAuthParameters before opening contexts).
 * A shared datasource has a single identity at a time, so keying by datasource id is safe.
 *
 * Not wired into any auth model yet — preserved delegation core; the full wiring design
 * lives in docs/dmp/kerberos-delegation/README.md.
 */
public final class KerberosDelegationContext {

    public static final class Delegation {
        public final Subject subject;   // null when delegation was attempted but failed
        public final String principal;
        public final String error;      // non-null when delegation failed (reason)

        public Delegation(@NotNull Subject subject, @NotNull String principal) {
            this(subject, principal, null);
        }

        private Delegation(@Nullable Subject subject, @NotNull String principal, @Nullable String error) {
            this.subject = subject;
            this.principal = principal;
            this.error = error;
        }

        /** Records that delegation was requested for {@code principal} but failed. */
        @NotNull
        public static Delegation failed(@NotNull String principal, @NotNull String error) {
            return new Delegation(null, principal, error);
        }
    }

    private static final Map<String, Delegation> DELEGATIONS = new ConcurrentHashMap<>();

    private KerberosDelegationContext() {
    }

    public static void put(@NotNull String dataSourceId, @NotNull Delegation delegation) {
        DELEGATIONS.put(dataSourceId, delegation);
    }

    @Nullable
    public static Delegation get(@NotNull String dataSourceId) {
        return DELEGATIONS.get(dataSourceId);
    }

    public static void clear(@NotNull String dataSourceId) {
        DELEGATIONS.remove(dataSourceId);
    }
}
