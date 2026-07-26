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

import org.ietf.jgss.GSSCredential;

/**
 * Hands the freshly built initiator credential from the auth model to the post-connect
 * configurer within ONE connect attempt.
 * <p>
 * {@code JDBCDataSource.openConnection} calls {@code authModel.initAuthentication(...)} and
 * {@code configurer.afterConnection(...)} in the same thread (the connect itself may run in a
 * worker when a timeout is set, but neither end of this handoff does), so a ThreadLocal is the
 * correct channel.
 * <p>
 * Deliberately NOT a map keyed by {@code container.getId()}: web sessions clone the global
 * project per user, so two users' connections share the container id — keying by id would
 * reintroduce exactly the cross-user identity substitution this bundle is fixing. And not
 * {@code connProperties} either: that Properties object goes straight into
 * {@code Driver.connect}, where a foreign object entry can break drivers.
 */
public final class KerberosConnectHandoff {

    private static final ThreadLocal<GSSCredential> PENDING = new ThreadLocal<>();

    private KerberosConnectHandoff() {
    }

    /** Called by the auth model right after the credential is built. */
    public static void offer(GSSCredential credential) {
        PENDING.set(credential);
    }

    /** Takes and clears the pending credential; null when nothing was offered on this thread. */
    public static GSSCredential take() {
        GSSCredential credential = PENDING.get();
        PENDING.remove();
        return credential;
    }

    /** Safety valve for the start/end of a connect attempt — drops any stale leftover. */
    public static void clear() {
        PENDING.remove();
    }
}
