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
package org.dmp.db.krb5.clickhouse;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.sql.Connection;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicBoolean;
import org.dmp.db.krb5.KerberosConnectHandoff;
import org.dmp.db.krb5.SpnegoTokenSupplier;
import org.ietf.jgss.GSSCredential;
import org.eclipse.core.runtime.IAdapterFactory;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.connection.DBPConnectionConfiguration;
import org.jkiss.dbeaver.model.impl.jdbc.JDBCConnectionConfigurer;
import org.jkiss.dbeaver.model.impl.jdbc.JDBCDataSource;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;

/**
 * Installs the per-request SPNEGO header into a freshly opened ClickHouse jdbc-v2 connection.
 * <p>
 * The connect itself is covered by a one-shot static token that
 * {@link ClickHouseAuthModelKerberos} puts into the JDBC properties — the
 * {@code ConnectionImpl} constructor makes exactly one HTTP request ({@code loadServerInfo}).
 * That static token must not be reused (ClickHouse accepts each token exactly once), so right
 * after the connect this configurer replaces it inside the private
 * {@code Client.configuration} map with a {@link SpnegoTokenSupplier.DynamicSpnegoHeader}
 * whose {@code toString()} yields a fresh token on every request, including driver retries.
 * The driver lives in its own classloader, hence reflection.
 * <p>
 * Wired through {@code JDBCDataSource.openConnection}, which adapts the data source to
 * {@link JDBCConnectionConfigurer} for every physical connection of the pool: the
 * {@link Factory} below is registered as an {@code org.eclipse.core.runtime.adapters}
 * extension and answers only for data sources whose auth model is {@code clickhouse_krb5} —
 * no DBeaver-fork code is touched.
 */
public class ClickHouseSpnegoConnectionConfigurer implements JDBCConnectionConfigurer {

    private static final Log log = Log.getLog(ClickHouseSpnegoConnectionConfigurer.class);

    private static final String AUTHORIZATION_CONFIG_KEY = "http_header_Authorization";

    private static final ClickHouseSpnegoConnectionConfigurer INSTANCE =
        new ClickHouseSpnegoConnectionConfigurer();
    private static final AtomicBoolean INSTALL_LOGGED = new AtomicBoolean();

    @Override
    public void beforeConnection(
        DBRProgressMonitor monitor,
        DBPConnectionConfiguration connectionInfo,
        Properties connectProps
    ) {
        // the one-shot connect token is set by the auth model; just make sure no credential
        // from an earlier failed attempt lingers on this thread
        KerberosConnectHandoff.clear();
    }

    @Override
    public void afterConnection(
        DBRProgressMonitor monitor,
        DBPConnectionConfiguration connectionInfo,
        Properties connectProps,
        Connection connection,
        Throwable error
    ) {
        try {
            installDynamicHeader(connectionInfo, connection, error);
        } finally {
            KerberosConnectHandoff.clear();
        }
    }

    private void installDynamicHeader(
        DBPConnectionConfiguration connectionInfo,
        Connection connection,
        Throwable error
    ) {
        if (connection == null || error != null) {
            return;
        }
        if (!ClickHouseAuthModelKerberos.AUTH_MODEL_ID.equals(connectionInfo.getAuthModelId())) {
            return;
        }
        GSSCredential credential = KerberosConnectHandoff.take();
        Method getClient;
        try {
            getClient = connection.getClass().getMethod("getClient");
        } catch (NoSuchMethodException e) {
            // v1 driver — no streaming client, nothing to inject into
            log.debug("KRB5: ClickHouse connection has no getClient() (v1 driver?), SPNEGO header not injected");
            return;
        }
        try {
            getClient.setAccessible(true);
            Object client = getClient.invoke(connection);
            Field configField = client.getClass().getDeclaredField("configuration");
            configField.setAccessible(true);
            @SuppressWarnings("unchecked")
            Map<String, Object> config = (Map<String, Object>) configField.get(client);
            if (config.get(AUTHORIZATION_CONFIG_KEY) instanceof SpnegoTokenSupplier.DynamicSpnegoHeader) {
                return;
            }
            if (credential == null) {
                // Fail-safe: without the connection's own credential the header must NOT be
                // installed — the connection will fail visibly on its next request instead of
                // minting tokens under whichever user authenticated last (global JAAS).
                log.error("KRB5: no initiator credential arrived from the auth model for ["
                    + connectionInfo.getHostName() + "]; per-request SPNEGO header NOT installed,"
                    + " the connection will fail on the next request");
                return;
            }
            config.put(AUTHORIZATION_CONFIG_KEY,
                new SpnegoTokenSupplier.DynamicSpnegoHeader(connectionInfo.getHostName(), credential));
            // The credential's own name is the only cheap way to see whose identity a
            // connection actually uses, without the JVM-global jgss debug flags
            String who;
            try {
                who = credential.getName() + ", ttl=" + credential.getRemainingLifetime() + "s";
            } catch (Exception e) {
                who = "<unresolvable: " + e.getMessage() + ">";
            }
            if (INSTALL_LOGGED.compareAndSet(false, true)) {
                log.info("KRB5: per-request SPNEGO Authorization header installed into the ClickHouse v2 client ["
                    + connectionInfo.getHostName() + ", initiator " + who + "]");
            } else {
                log.debug("KRB5: per-request SPNEGO header installed [" + connectionInfo.getHostName()
                    + ", initiator " + who + "]");
            }
        } catch (Exception e) {
            // Every request after loadServerInfo will replay the connect token and be refused
            log.error("KRB5: failed to install the per-request SPNEGO header into the ClickHouse v2 client;"
                + " the connection will fail on the next request", e);
        }
    }

    /**
     * Adapter factory consulted by {@code GeneralUtils.adapt(dataSource, JDBCConnectionConfigurer.class)}.
     * Answers only for ClickHouse Kerberos data sources, so every other connection keeps the
     * no-configurer fast path.
     */
    public static final class Factory implements IAdapterFactory {

        @Override
        public <T> T getAdapter(Object adaptableObject, Class<T> adapterType) {
            if (adapterType == JDBCConnectionConfigurer.class
                && adaptableObject instanceof JDBCDataSource dataSource
                && ClickHouseAuthModelKerberos.AUTH_MODEL_ID.equals(
                    dataSource.getContainer().getActualConnectionConfiguration().getAuthModelId())
            ) {
                return adapterType.cast(INSTANCE);
            }
            return null;
        }

        @Override
        public Class<?>[] getAdapterList() {
            return new Class<?>[]{JDBCConnectionConfigurer.class};
        }
    }
}
