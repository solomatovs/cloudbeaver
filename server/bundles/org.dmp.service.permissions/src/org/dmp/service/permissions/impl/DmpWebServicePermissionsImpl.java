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
package org.dmp.service.permissions.impl;

import io.cloudbeaver.DBWebException;
import io.cloudbeaver.model.WebGroupPropertiesInfo;
import io.cloudbeaver.model.session.WebSession;
import io.cloudbeaver.service.security.EmbeddedSecurityControllerFactory;
import io.cloudbeaver.service.security.db.CBDatabase;
import org.dmp.sm.permissions.DmpGlobalPermission;
import org.dmp.sm.permissions.DmpGlobalPermissionDescriptor;
import org.dmp.sm.permissions.DmpGlobalPermissionGrant;
import org.dmp.sm.permissions.DmpGlobalPermissionsController;
import org.dmp.sm.permissions.DmpGlobalPermissionsRegistry;
import org.dmp.service.permissions.DmpWebServicePermissions;
import org.dmp.service.permissions.model.DmpWebGlobalPermissionInfo;
import org.dmp.service.permissions.model.DmpWebSubjectInfo;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.exec.DBCException;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Port of EE io.cloudbeaver.service.permissions.impl.WebServiceGlobalPermissions.
 * <p>
 * Caller opens and closes {@link Connection} via {@link #openConnection()}.
 */
public class DmpWebServicePermissionsImpl implements DmpWebServicePermissions {

    private final DmpGlobalPermissionsController permissionsController;

    public DmpWebServicePermissionsImpl() {
        this.permissionsController = new DmpGlobalPermissionsController();
    }

    /**
     * Opens a connection to the CloudBeaver internal database (shov S1).
     */
    public static Connection openConnection() throws DBException {
        CBDatabase db = EmbeddedSecurityControllerFactory.getDbInstance();
        if (db == null) {
            throw new DBException("CloudBeaver internal database is not initialized yet");
        }
        try {
            return db.openConnection();
        } catch (SQLException e) {
            throw new DBCException("Error opening connection to internal database", e);
        }
    }

    @Override
    public List<DmpWebGlobalPermissionInfo> getGlobalPermissionsDefaultsState(WebSession webSession) throws DBWebException {
        try (Connection dbCon = openConnection()) {
            return permissionsController.getGlobalDefaultPermissions(dbCon).stream()
                .map(p -> new DmpWebGlobalPermissionInfo(p, null))
                .collect(Collectors.toList());
        } catch (Exception e) {
            throw new DBWebException("Error getting global permissions defaults", e);
        }
    }

    @Override
    public WebGroupPropertiesInfo<DmpGlobalPermissionDescriptor> getGlobalPermissionsDefaultsDescriptors(WebSession webSession) throws DBWebException {
        return new WebGroupPropertiesInfo<>(webSession, DmpGlobalPermissionsRegistry.getInstance().getPermissionsGroups());
    }

    @Override
    public List<DmpWebGlobalPermissionInfo> getSubjectGrantedPermissions(WebSession webSession, String subjectId) throws DBWebException {
        try (Connection dbCon = openConnection()) {
            return permissionsController.getGrantedGlobalPermissions(dbCon, subjectId).stream()
                .map(grant -> new DmpWebGlobalPermissionInfo(
                    new DmpGlobalPermission(grant.getPermissionId(), grant.isEnabled()),
                    new DmpWebSubjectInfo(grant.getSubjectId(), grant.getSubjectType())
                ))
                .collect(Collectors.toList());
        } catch (Exception e) {
            throw new DBWebException("Error getting global permissions grants for subject '" + subjectId + "'", e);
        }
    }

    @Override
    public List<DmpWebGlobalPermissionInfo> setGlobalPermissionsDefault(WebSession webSession, List<DmpGlobalPermission> newDefaults) throws DBWebException {
        try (Connection dbCon = openConnection()) {
            permissionsController.setGlobalDefaultPermissions(dbCon, newDefaults, webSession.getUserId());
            return this.getGlobalPermissionsDefaultsState(webSession);
        } catch (Exception e) {
            throw new DBWebException("Error setting global permissions defaults", e);
        }
    }

    @Override
    public List<DmpWebGlobalPermissionInfo> setSubjectGlobalPermissions(WebSession webSession, String subjectId, List<DmpGlobalPermission> newPermissions) throws DBWebException {
        try (Connection dbCon = openConnection()) {
            permissionsController.setGlobalSubjectPermissions(dbCon, subjectId, newPermissions, webSession.getUserId());
            return this.getSubjectGrantedPermissions(webSession, subjectId);
        } catch (Exception e) {
            throw new DBWebException("Error grant global permissions to subject", e);
        }
    }
}
