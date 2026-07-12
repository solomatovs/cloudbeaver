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
 * The CloudBeaver service account (keytab) logs in as an initiator, then uses
 * {@link ExtendedGSSCredential#impersonate} to obtain a credential FOR the logged-in
 * user (S4U2self). That impersonated credential is placed into a fresh Subject's private
 * credentials — pgjdbc (MakeGSS) picks a GSSCredential out of the ambient Subject and
 * initiates the context to the DB SPN under it, which triggers S4U2proxy at the KDC.
 * AD must trust the service account for constrained delegation (protocol transition) to
 * that DB SPN.
 */
public final class KerberosDelegation {

    private static final Oid KRB5_MECH = createOid("1.2.840.113554.1.2.2");
    private static final Log log = Log.getLog(KerberosDelegation.class);

    private KerberosDelegation() {
    }

    /**
     * Builds a Subject carrying a delegated (impersonated) GSSCredential for {@code userPrincipal}.
     *
     * @param servicePrincipal the CloudBeaver service SPN used as the delegating initiator
     *                         (e.g. HTTP/cloudbeaver.loshara.com)
     * @param serviceKeytab    keytab holding the service principal's keys
     * @param userPrincipal    the impersonated user, full name user@REALM
     */
    @NotNull
    public static Subject impersonate(
        @NotNull String servicePrincipal,
        @NotNull String serviceKeytab,
        @NotNull String userPrincipal
    ) throws DBException {
        Subject serviceSubject = KerberosLogin.loginFromKeytab(servicePrincipal, serviceKeytab, true);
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
            log.debug("Kerberos delegation: impersonated '" + userPrincipal + "' via '" + servicePrincipal + "'");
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
