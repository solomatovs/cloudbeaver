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
package org.dmp.db.krb5;

import java.util.Base64;
import org.ietf.jgss.GSSContext;
import org.ietf.jgss.GSSManager;
import org.ietf.jgss.GSSName;
import org.ietf.jgss.Oid;
import org.jkiss.dbeaver.Log;

/**
 * Fresh SPNEGO tokens for services that authenticate Kerberos over HTTP (ClickHouse).
 * <p>
 * ClickHouse accepts each SPNEGO token exactly once, so a token is generated per request and
 * sent preemptively — no 401/Negotiate round-trip, which would be impossible for a chunked
 * streaming body anyway. JGSS picks the ticket up through the JAAS entry
 * ({@code com.sun.security.jgss.krb5.initiate}, ticketCache) and the {@code java.security.*}
 * system properties installed by {@link AuthModelKerberos} when the connection was opened,
 * with {@code javax.security.auth.useSubjectCredsOnly=false}; no {@code Subject.doAs} needed.
 */
public final class SpnegoTokenSupplier {

    private static final Log log = Log.getLog(SpnegoTokenSupplier.class);

    private static final String SPNEGO_OID = "1.3.6.1.5.5.2";

    private SpnegoTokenSupplier() {
    }

    /**
     * A one-shot {@code Authorization} header value ({@code Negotiate <base64>}) for
     * {@code HTTP@host}. Thread-safe: every call builds and disposes its own GSS context.
     *
     * @throws IllegalStateException with the underlying cause when no token can be produced
     *                               (expired TGT, missing JAAS entry, unresolvable SPN)
     */
    public static String negotiateHeader(String host) {
        GSSContext context = null;
        try {
            GSSManager manager = GSSManager.getInstance();
            GSSName serverName = manager.createName("HTTP@" + host, GSSName.NT_HOSTBASED_SERVICE);
            context = manager.createContext(
                serverName, new Oid(SPNEGO_OID), null, GSSContext.DEFAULT_LIFETIME);
            context.requestMutualAuth(false);
            context.requestCredDeleg(false);
            byte[] token = context.initSecContext(new byte[0], 0, 0);
            return "Negotiate " + Base64.getEncoder().encodeToString(token);
        } catch (Exception e) {
            // Without this the failure surfaces as an opaque driver-side 403
            log.error("Failed to obtain a Kerberos SPNEGO token for HTTP@" + host, e);
            throw new IllegalStateException("Failed to obtain a Kerberos ticket for HTTP@" + host
                + " (expired TGT? is the connection authenticated?): " + e.getMessage(), e);
        } finally {
            if (context != null) {
                try {
                    context.dispose();
                } catch (Exception ignored) {
                }
            }
        }
    }

    /**
     * Value object for the ClickHouse jdbc-v2 client configuration. The driver renders
     * {@code http_header_*} configuration entries with {@code String.valueOf(value)} on
     * EVERY request ({@code HttpAPIClientHelper.addHeaders}), so an object value survives
     * the driver's per-request configuration copies (the reference is copied, never the
     * string) and {@link #toString()} yields a fresh token each time — which is exactly
     * what ClickHouse's accept-once SPNEGO validation requires.
     */
    public static final class DynamicSpnegoHeader {

        private final String host;

        public DynamicSpnegoHeader(String host) {
            this.host = host;
        }

        @Override
        public String toString() {
            return negotiateHeader(host);
        }
    }
}
