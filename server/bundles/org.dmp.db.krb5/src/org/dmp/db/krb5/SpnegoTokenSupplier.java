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
import org.ietf.jgss.GSSCredential;
import org.ietf.jgss.GSSException;
import org.ietf.jgss.GSSManager;
import org.ietf.jgss.GSSName;
import org.ietf.jgss.Oid;
import org.jkiss.dbeaver.Log;

/**
 * Fresh SPNEGO tokens for services that authenticate Kerberos over HTTP (ClickHouse).
 * <p>
 * ClickHouse accepts each SPNEGO token exactly once, so a token is generated per request and
 * sent preemptively — no 401/Negotiate round-trip, which would be impossible for a chunked
 * streaming body anyway. Every token is minted from the EXPLICIT {@link GSSCredential} of the
 * connection ({@code AuthModelKerberosCredentials.getInitiatorCredential()}): JGSS never
 * consults the JVM-global JAAS {@link javax.security.auth.login.Configuration} or the thread's
 * ambient Subject, so concurrent Kerberos connections of different web users cannot leak into
 * each other's identity (docs/dmp/kerberos-multiuser/analysis.md, scenario S1).
 */
public final class SpnegoTokenSupplier {

    private static final Log log = Log.getLog(SpnegoTokenSupplier.class);

    private static final String SPNEGO_OID = "1.3.6.1.5.5.2";

    private SpnegoTokenSupplier() {
    }

    /**
     * A one-shot {@code Authorization} header value ({@code Negotiate <base64>}) for
     * {@code HTTP@host}, minted from {@code credential} and nothing else. Thread-safe: every
     * call builds and disposes its own GSS context; the credential itself is an immutable
     * holder shared by all requests of one connection.
     *
     * @param credential the connection's initiator credential; must not be null — a null here
     *                   would silently fall back to the global JAAS resolution this class
     *                   exists to avoid
     * @throws IllegalStateException with the underlying cause when no token can be produced
     *                               (expired TGT, unresolvable SPN)
     */
    public static String negotiateHeader(String host, GSSCredential credential) {
        if (credential == null) {
            // Fail-safe (plan I5): better an explicit connection error than a token minted
            // under whichever user authenticated last.
            throw new IllegalStateException(
                "No Kerberos initiator credential for HTTP@" + host + " — reconnect the connection");
        }
        GSSContext context = null;
        try {
            GSSManager manager = GSSManager.getInstance();
            GSSName serverName = manager.createName("HTTP@" + host, GSSName.NT_HOSTBASED_SERVICE);
            context = manager.createContext(
                serverName, new Oid(SPNEGO_OID), credential, GSSContext.DEFAULT_LIFETIME);
            context.requestMutualAuth(false);
            context.requestCredDeleg(false);
            byte[] token = context.initSecContext(new byte[0], 0, 0);
            return "Negotiate " + Base64.getEncoder().encodeToString(token);
        } catch (Exception e) {
            // Without this the failure surfaces as an opaque driver-side 403
            log.error("Failed to obtain a Kerberos SPNEGO token for HTTP@" + host, e);
            if (isExpired(credential, e)) {
                throw new IllegalStateException("Kerberos ticket for HTTP@" + host
                    + " has expired — reconnect the connection", e);
            }
            throw new IllegalStateException("Failed to obtain a Kerberos ticket for HTTP@" + host
                + ": " + e.getMessage(), e);
        } finally {
            if (context != null) {
                try {
                    context.dispose();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private static boolean isExpired(GSSCredential credential, Exception cause) {
        if (cause instanceof GSSException gsse
            && (gsse.getMajor() == GSSException.CREDENTIALS_EXPIRED
                || gsse.getMajor() == GSSException.CONTEXT_EXPIRED)) {
            return true;
        }
        try {
            return credential.getRemainingLifetime() <= 0;
        } catch (GSSException ignored) {
            return false;
        }
    }

    /**
     * Value object for the ClickHouse jdbc-v2 client configuration. The driver renders
     * {@code http_header_*} configuration entries with {@code String.valueOf(value)} on
     * EVERY request ({@code HttpAPIClientHelper.addHeaders}), so an object value survives
     * the driver's per-request configuration copies (the reference is copied, never the
     * string) and {@link #toString()} yields a fresh token each time — which is exactly
     * what ClickHouse's accept-once SPNEGO validation requires.
     * <p>
     * Holds the connection's credential, so the header keeps minting tokens under the right
     * identity no matter what other connections do to global state. The credential is not
     * {@code dispose()}d anywhere: it lives exactly as long as this header inside the
     * driver's {@code Client.configuration}, i.e. dies with the connection.
     */
    public static final class DynamicSpnegoHeader {

        private final String host;
        private final GSSCredential credential;

        public DynamicSpnegoHeader(String host, GSSCredential credential) {
            this.host = host;
            this.credential = credential;
        }

        @Override
        public String toString() {
            return negotiateHeader(host, credential);
        }
    }
}
