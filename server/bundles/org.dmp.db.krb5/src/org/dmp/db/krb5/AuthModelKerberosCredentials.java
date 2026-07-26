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

import javax.security.auth.Subject;
import org.ietf.jgss.GSSCredential;
import org.jkiss.dbeaver.model.access.DBAAuthSubjectCredentials;
import org.jkiss.dbeaver.model.impl.auth.AuthModelDatabaseNativeCredentials;
import org.jkiss.dbeaver.model.meta.Property;

public class AuthModelKerberosCredentials
    extends AuthModelDatabaseNativeCredentials
    implements DBAAuthSubjectCredentials {

    private String krbRealmName;
    private String principal;
    private String krb5ConfPath;
    private boolean showDebugInfo;
    private transient String resolvedTicketCachePath;
    private transient Subject authSubject;
    private transient GSSCredential initiatorCredential;

    /**
     * Absolute path of the ticket cache actually used by {@link AuthModelKerberos} for this
     * connection attempt: a temporary file created by the model. Never persisted, and the only
     * ticket cache there is — obtaining the ticket externally is not supported.
     */
    public String getResolvedTicketCachePath() {
        return this.resolvedTicketCachePath;
    }

    public void setResolvedTicketCachePath(String resolvedTicketCachePath) {
        this.resolvedTicketCachePath = resolvedTicketCachePath;
    }

    /**
     * Kerberos identity, always in the {@code user@REALM} form — the single input from which the
     * realm is derived. Not a form field of its own: see {@link #getKrbRealmName()}.
     */
    @Property(order = 1, required = true, nonSecuredProperty = true)
    public String getPrincipal() {
        return this.principal;
    }

    public void setPrincipal(String principal) {
        this.principal = principal;
    }

    /**
     * Re-declared only to relabel it: this is the domain password of the principal, used to get
     * the Kerberos ticket, not a password the database ever sees.
     */
    @Property(order = 2, required = true, password = true)
    @Override
    public String getUserPassword() {
        return super.getUserPassword();
    }

    /**
     * Name to present to the database. Optional: left empty it is the principal without its realm,
     * which is what it is in nearly every setup. Re-declared to place it after the principal and
     * the password, and to label it for what it is — the Kerberos identity is the principal.
     */
    @Property(order = 3)
    @Override
    public String getUserName() {
        return super.getUserName();
    }

    /**
     * Realm, parsed out of the principal. Deliberately not a {@code @Property}: entering it
     * separately would allow it to disagree with the principal, and the model would then have to
     * guess which one wins.
     */
    public String getKrbRealmName() {
        return this.krbRealmName;
    }

    public void setKrbRealmName(String krbRealmName) {
        this.krbRealmName = krbRealmName;
    }

    /**
     * Path of the krb5.conf on the server — the one place every Kerberos setting comes from
     * (KDC hosts, UDP/TCP preference, canonicalization, encryption types). Deliberately the only
     * such field: form fields for individual settings would silently override the file, which is
     * how a connection ends up behaving differently from what its krb5.conf says.
     */
    @Property(order = 4, required = true, nonSecuredProperty = true)
    public String getKrb5ConfPath() {
        return this.krb5ConfPath;
    }

    public void setKrb5ConfPath(String krb5ConfPath) {
        this.krb5ConfPath = krb5ConfPath;
    }

    /**
     * Turns on {@code sun.security.krb5.debug} / {@code sun.security.jgss.debug} and JAAS debug
     * for the connection. Read by the core model for every driver; hiding it would leave web
     * users with no way to diagnose a failing handshake.
     */
    @Property(order = 5, nonSecuredProperty = true)
    public boolean isShowDebugInfo() {
        return this.showDebugInfo;
    }

    public void setShowDebugInfo(boolean showDebugInfo) {
        this.showDebugInfo = showDebugInfo;
    }

    @Override
    public Subject getAuthSubject() {
        return this.authSubject;
    }

    public void setAuthSubject(Subject authSubject) {
        this.authSubject = authSubject;
    }

    /**
     * This connection's Kerberos identity as an INITIATE-only credential
     * ({@link AuthModelKerberos.IdentityBinding#EXPLICIT_CREDENTIAL} mode). Shared by all
     * token generations of one connection, never by two connections. Transient by nature —
     * it exists only between initAuthentication and the driver picking it up.
     */
    public GSSCredential getInitiatorCredential() {
        return this.initiatorCredential;
    }

    public void setInitiatorCredential(GSSCredential initiatorCredential) {
        this.initiatorCredential = initiatorCredential;
    }
}