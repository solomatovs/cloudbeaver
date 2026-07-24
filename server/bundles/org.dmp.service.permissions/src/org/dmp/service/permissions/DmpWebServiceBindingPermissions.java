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
package org.dmp.service.permissions;

import graphql.schema.DataFetchingEnvironment;
import io.cloudbeaver.DBWebException;
import io.cloudbeaver.server.WebAppUtils;
import io.cloudbeaver.service.DBWBindingContext;
import io.cloudbeaver.service.WebServiceBindingBase;
import org.dmp.sm.permissions.DmpGlobalPermission;
import org.dmp.sm.permissions.DmpGlobalPermissionsController;
import org.dmp.sm.permissions.DmpGlobalPermissionsRegistry;
import org.dmp.sm.permissions.DmpGlobalPermissionsSchema;
import org.dmp.service.permissions.impl.DmpWebServicePermissionsImpl;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;

import java.sql.Connection;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Port of EE io.cloudbeaver.service.permissions.WebServiceBindingGlobalPermissions.
 * <p>
 * S3: Registers GraphQL data fetchers for permissionsDefaults, permissionsDefaultsState,
 * permissionsGrantedToSubject, permissionsSetDefaults, permissionsGrantToSubject.
 * <p>
 * S2: Overrides the {@code sessionPermissions} data fetcher to inject global permission
 * IDs into the session's permission set, following the algorithm of
 * {@code CBEmbeddedSecurityControllerPro.getUserPermissions(userId)}.
 * <p>
 * Ordering: service bindings run in bundle resolution order, which is alphabetical by
 * bundle symbolic name in the Tycho-materialized product (bundles.info) — org.dmp.* comes
 * after io.cloudbeaver.*, so this registration wins for {@code sessionPermissions}.
 */
public class DmpWebServiceBindingPermissions extends WebServiceBindingBase<DmpWebServicePermissions> {

    private static final Log log = Log.getLog(DmpWebServiceBindingPermissions.class);

    public DmpWebServiceBindingPermissions() {
        super(DmpWebServicePermissions.class, new DmpWebServicePermissionsImpl(), "schema/service.dmp.permissions.graphqls");
    }

    @Override
    public void bindWiring(DBWBindingContext model) throws DBWebException {
        // DDL + синхронизация дефолтов — однократно при старте.
        // К этому моменту CBDatabase уже инициализирован и все бандлы зарезолвлены.
        try (Connection dbCon = DmpWebServicePermissionsImpl.openConnection()) {
            DmpGlobalPermissionsSchema.ensureSchema(dbCon);
            new DmpGlobalPermissionsController().syncDefaultsIfNeeded(dbCon);
        } catch (DBException e) {
            log.warn("Failed to init global permissions: " + e.getMessage(), e);
        } catch (Exception e) {
            log.warn("Failed to init global permissions: " + e.getMessage(), e);
        }

        // ---- S3: Admin GraphQL operations ----
        model.getQueryType()
            .dataFetcher("permissionsDefaults", env ->
                ((DmpWebServicePermissions) getService(env)).getGlobalPermissionsDefaultsDescriptors(
                    getWebSession(env)
                )
            )
            .dataFetcher("permissionsDefaultsState", env ->
                ((DmpWebServicePermissions) getService(env)).getGlobalPermissionsDefaultsState(
                    getWebSession(env)
                )
            )
            .dataFetcher("permissionsGrantedToSubject", env ->
                ((DmpWebServicePermissions) getService(env)).getSubjectGrantedPermissions(
                    getWebSession(env),
                    getArgumentVal(env, "subjectId")
                )
            );

        model.getMutationType()
            .dataFetcher("permissionsSetDefaults", env ->
                ((DmpWebServicePermissions) getService(env)).setGlobalPermissionsDefault(
                    getWebSession(env),
                    getNewDefaults(env)
                )
            )
            .dataFetcher("permissionsGrantToSubject", env ->
                ((DmpWebServicePermissions) getService(env)).setSubjectGlobalPermissions(
                    getWebSession(env),
                    getArgumentVal(env, "subjectId"),
                    getNewDefaults(env)
                )
            );

        // ---- S2: Override sessionPermissions ----
        model.getQueryType().dataFetcher("sessionPermissions", env -> {
            Set<String> perms = new LinkedHashSet<>(getWebSession(env).getSessionPermissions());

            if (perms.contains("admin")) {
                // Admin gets all registered global permission IDs
                perms.addAll(DmpGlobalPermissionsRegistry.getInstance().getPermissionsMap().keySet());
            } else {
                DmpGlobalPermissionsController controller = new DmpGlobalPermissionsController();
                String userId = getWebSession(env).getUserId();

                try (Connection dbCon = DmpWebServicePermissionsImpl.openConnection()) {
                    if (userId == null || getWebSession(env).getUser() == null) {
                        // Anonymous user
                        String anonymousUserTeam =
                            WebAppUtils.getWebApplication().getAppConfiguration().getAnonymousUserTeam();
                        perms.addAll(controller.getAnonymousUserPermissions(dbCon, anonymousUserTeam));
                    } else {
                        // Authenticated non-admin user
                        perms.addAll(controller.getGlobalUserPermissions(dbCon, userId));
                    }
                } catch (DBException e) {
                    log.warn("Error reading global permissions for user " + userId, e);
                } catch (Exception e) {
                    log.warn("Error reading global permissions for user " + userId, e);
                }
            }

            return perms;
        });
    }

    private List<DmpGlobalPermission> getNewDefaults(DataFetchingEnvironment env) throws DBWebException {
        List<Map<String, Object>> permissions = getArgumentVal(env, "permissions");
        List<DmpGlobalPermission> mapped = new ArrayList<>();
        for (Map<String, Object> permission : permissions) {
            String id = (String) permission.get("id");
            boolean enabled = (Boolean) permission.get("enabled");
            mapped.add(new DmpGlobalPermission(id, enabled));
        }
        return mapped;
    }
}
