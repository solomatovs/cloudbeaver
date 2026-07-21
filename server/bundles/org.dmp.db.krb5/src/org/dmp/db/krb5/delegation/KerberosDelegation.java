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

import com.sun.security.jgss.ExtendedGSSCredential;
import org.jkiss.code.NotNull;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.ietf.jgss.GSSCredential;
import org.ietf.jgss.GSSManager;
import org.ietf.jgss.GSSName;
import org.ietf.jgss.Oid;

import javax.security.auth.Subject;
import java.security.PrivilegedExceptionAction;

/**
 * Constrained delegation with protocol transition (S4U2self + S4U2proxy).
 *
 * The service account (logged in by password or keytab) is the initiator, then uses
 * {@link ExtendedGSSCredential#impersonate} to obtain a credential FOR the logged-in
 * user (S4U2self). That impersonated credential is placed into a fresh Subject's private
 * credentials — pgjdbc (MakeGSS) picks a GSSCredential out of the ambient Subject and
 * initiates the context to the DB SPN under it, which triggers S4U2proxy at the KDC.
 * AD must trust the service account for constrained delegation (protocol transition) to
 * that DB SPN.
 *
 * Not wired into any auth model yet — preserved delegation core; the full wiring design
 * lives in docs/dmp/kerberos-delegation/README.md.
 */
public final class KerberosDelegation {

    private static final Oid KRB5_MECH = createOid("1.2.840.113554.1.2.2");
    private static final Log log = Log.getLog(KerberosDelegation.class);

    private KerberosDelegation() {
    }

    /**
     * S4U on an already-authenticated service Subject (from the service account password
     * login). Builds a fresh Subject carrying a delegated GSSCredential for {@code userPrincipal}.
     *
     * @param serviceSubject a logged-in initiator Subject holding the service account TGT
     * @param userPrincipal  the impersonated user, full name user@REALM
     */
    @NotNull
    public static Subject impersonate(
        @NotNull Subject serviceSubject,
        @NotNull String userPrincipal
    ) throws DBException {
        try {
            GSSCredential impersonated = Subject.doAs(serviceSubject,
                (PrivilegedExceptionAction<GSSCredential>) () -> {
                    GSSManager manager = GSSManager.getInstance();
                    // The service's own initiator credential (uses the service TGT under doAs)
                    GSSCredential serviceCred = manager.createCredential(
                        null, GSSCredential.DEFAULT_LIFETIME, KRB5_MECH, GSSCredential.INITIATE_ONLY);
                    GSSName userName = manager.createName(userPrincipal, GSSName.NT_USER_NAME);
                    // S4U2self: get a credential representing the user
                    return ((ExtendedGSSCredential) serviceCred).impersonate(userName);
                });
            Subject delegated = new Subject();
            delegated.getPrivateCredentials().add(impersonated);
            String via = serviceSubject.getPrincipals().stream().findFirst()
                .map(java.security.Principal::getName).orElse("service account");
            log.debug("Kerberos delegation: impersonated '" + userPrincipal + "' via '" + via + "'");
            return delegated;
        } catch (Exception e) {
            Throwable cause = e instanceof java.security.PrivilegedActionException ? e.getCause() : e;
            throw new DBException("Kerberos S4U impersonation of '" + userPrincipal + "' failed: "
                + cause.getMessage(), cause);
        }
    }

    private static Oid createOid(String oid) {
        try {
            return new Oid(oid);
        } catch (Exception e) {
            throw new IllegalStateException("Invalid OID " + oid, e);
        }
    }
}
