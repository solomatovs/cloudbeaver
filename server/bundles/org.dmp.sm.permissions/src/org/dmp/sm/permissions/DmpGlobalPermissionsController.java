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
package org.dmp.sm.permissions;

import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.exec.DBCException;
import org.jkiss.dbeaver.model.impl.app.ApplicationRegistry;
import org.jkiss.dbeaver.model.impl.jdbc.exec.JDBCTransaction;
import org.jkiss.dbeaver.model.preferences.DBPPreferenceStore;
import org.jkiss.dbeaver.model.security.SMSubjectType;
import org.jkiss.dbeaver.model.security.exception.SMException;
import org.jkiss.dbeaver.model.sql.SQLUtils;
import org.jkiss.dbeaver.runtime.DBWorkbench;
import org.jkiss.utils.CommonUtils;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Port of EE io.cloudbeaver.service.security.CBEmbeddedSecurityControllerPro
 * SQL-logic methods (getGlobalUserPermissions, getGlobalDefaultPermissions,
 * setGlobalDefaultPermissions, getGrantedGlobalPermissions, setGlobalSubjectPermissions,
 * getAnonymousUserPermissions, initialize-sync, modifyIfOldValueFromConfiguration, etc.)
 * <p>
 * All methods take a {@link Connection} parameter — the caller is responsible
 * for opening and closing it (typically via {@code EmbeddedSecurityControllerFactory
 * .getDbInstance().openConnection()} from the service layer).
 * <p>
 * DDL is handled by {@link DmpGlobalPermissionsSchema#ensureSchema(Connection)},
 * called from {@code CBDatabase.initializeSchema()} at startup.
 * Seed-data sync is triggered once via {@link #syncDefaultsIfNeeded(Connection)}.
 */
public class DmpGlobalPermissionsController {

    private static final Log log = Log.getLog(DmpGlobalPermissionsController.class);

    // ---- boolean helpers (port of CBEmbeddedSecurityController helpers) ----

    private static String booleanToString(boolean value) {
        return value ? "Y" : "N";
    }

    private static boolean stringToBoolean(String value) {
        return "Y".equals(value);
    }

    // ---- public API (ported methods) ----

    /**
     * Port of {@code CBEmbeddedSecurityControllerPro.getGlobalDefaultPermissions()}.
     */
    public List<DmpGlobalPermission> getGlobalDefaultPermissions(Connection dbCon) throws DBException {
        List<DmpGlobalPermission> defaultPermissions = new ArrayList<>();
        try {
            try (PreparedStatement dbStat = dbCon.prepareStatement(
                "SELECT PERMISSION_ID,ENABLED_BY_DEFAULT FROM {table_prefix}CB_GLOBAL_PERMISSIONS_DEFAULTS\nWHERE DELETED=?\n"
            )) {
                dbStat.setString(1, booleanToString(false));
                try (ResultSet dbResult = dbStat.executeQuery()) {
                    while (dbResult.next()) {
                        String permissionId = dbResult.getString(1);
                        boolean enabled = stringToBoolean(dbResult.getString(2));
                        defaultPermissions.add(new DmpGlobalPermission(permissionId, enabled));
                    }
                }
            }
            return defaultPermissions;
        } catch (SQLException e) {
            throw new SMException("Error getting global default permissions: " + e.getMessage(), e);
        }
    }

    /**
     * Port of {@code CBEmbeddedSecurityControllerPro.setGlobalDefaultPermissions()}.
     * <p>
     * Deviation: EE emits an {@code addSubjectPermissionsUpdateEvent} at the end
     * (requires EE {@code ServletAuthApplicationPro}); skipped here (&sect;4.2 &sup1;2).
     */
    public void setGlobalDefaultPermissions(Connection dbCon, List<DmpGlobalPermission> permissions, String grantorId) throws DBException {
        try {
            try (PreparedStatement dbStat = dbCon.prepareStatement(
                "UPDATE {table_prefix}CB_GLOBAL_PERMISSIONS_DEFAULTS SET ENABLED_BY_DEFAULT=? WHERE PERMISSION_ID=?"
            )) {
                for (DmpGlobalPermission permission : permissions) {
                    dbStat.setString(1, booleanToString(permission.isEnabled()));
                    dbStat.setString(2, permission.getId());
                    dbStat.addBatch();
                }
                dbStat.executeBatch();
            }
        } catch (Exception e) {
            throw new DBException("Error updating permissions: " + e.getMessage(), e);
        }
    }

    /**
     * Port of {@code CBEmbeddedSecurityControllerPro.setGlobalSubjectPermissions()}.
     * <p>
     * Deviation: EE emits an {@code addSubjectPermissionsUpdateEvent} at the end;
     * skipped here (&sect;4.2 &sup1;2).
     */
    public void setGlobalSubjectPermissions(Connection dbCon, String subjectId, List<DmpGlobalPermission> permissions, String grantorId) throws DBException, SQLException {
        if (!CommonUtils.isEmpty(permissions)) {
            Map<String, DmpGlobalPermission> defaultPermissions = this.getGlobalDefaultPermissions(dbCon)
                .stream()
                .collect(Collectors.toMap(DmpGlobalPermission::getId, Function.identity()));
            List<DmpGlobalPermission> forInsert = new ArrayList<>();

            for (DmpGlobalPermission permission : permissions) {
                DmpGlobalPermission defaultValue = defaultPermissions.get(permission.getId());
                if (defaultValue == null) {
                    throw new SMException("Unknown permission '" + permission.getId() + "'");
                }
                if (defaultValue.isEnabled() != permission.isEnabled()) {
                    forInsert.add(permission);
                }
            }

            JDBCTransaction txn = new JDBCTransaction(dbCon);
            try {
                try {
                    String deleteSql = "DELETE FROM {table_prefix}CB_GLOBAL_PERMISSIONS WHERE SUBJECT_ID=? AND PERMISSION_ID IN ("
                        + SQLUtils.generateParamList(permissions.size())
                        + ")";

                    try (PreparedStatement dbStat = dbCon.prepareStatement(deleteSql)) {
                        int paramIndex = 1;
                        dbStat.setString(paramIndex++, subjectId);

                        for (DmpGlobalPermission permission : permissions) {
                            dbStat.setString(paramIndex++, permission.getId());
                        }

                        dbStat.execute();
                    }

                    if (!CommonUtils.isEmpty(forInsert)) {
                        try (PreparedStatement dbStat = dbCon.prepareStatement(
                            "INSERT INTO {table_prefix}CB_GLOBAL_PERMISSIONS(SUBJECT_ID,PERMISSION_ID,IS_ENABLED,GRANTED_BY) VALUES(?,?,?,?)"
                        )) {
                            for (DmpGlobalPermission permission : forInsert) {
                                dbStat.setString(1, subjectId);
                                dbStat.setString(2, permission.getId());
                                dbStat.setString(3, booleanToString(permission.isEnabled()));
                                dbStat.setString(4, grantorId);
                                dbStat.addBatch();
                            }

                            dbStat.executeBatch();
                        }
                    }

                    txn.commit();
                } catch (SQLException e) {
                    txn.rollback();
                }
            } catch (Throwable t) {
                try {
                    txn.close();
                } catch (Throwable suppressed) {
                    t.addSuppressed(suppressed);
                }
                throw t;
            }

            txn.close();
        }
    }

    /**
     * Port of {@code CBEmbeddedSecurityControllerPro.getGrantedGlobalPermissions()}.
     */
    public List<DmpGlobalPermissionGrant> getGrantedGlobalPermissions(Connection dbCon, String subjectId) throws DBException {
        SMSubjectType subjectType = this.getSubjectType(dbCon, subjectId);
        if (subjectType == null) {
            throw new SMException("Unknown subject '" + subjectId + "'");
        }

        List<DmpGlobalPermissionGrant> permissions = new ArrayList<>();

        try {
            try (PreparedStatement dbStat = dbCon.prepareStatement(
                "SELECT GP.PERMISSION_ID, GP.IS_ENABLED\nFROM {table_prefix}CB_GLOBAL_PERMISSIONS GP\nWHERE GP.SUBJECT_ID=?\n"
            )) {
                dbStat.setString(1, subjectId);

                try (ResultSet dbResult = dbStat.executeQuery()) {
                    while (dbResult.next()) {
                        String permissionId = dbResult.getString(1);
                        boolean isEnabled = stringToBoolean(dbResult.getString(2));
                        permissions.add(new DmpGlobalPermissionGrant(new DmpGlobalPermission(permissionId, isEnabled), subjectId, subjectType));
                    }
                }
            }

            if (subjectType == SMSubjectType.user) {
                List<String> teams = this.getUserTeamIds(dbCon, subjectId);
                if (!CommonUtils.isEmpty(teams)) {
                    String sql = "SELECT GP.PERMISSION_ID, GP.IS_ENABLED, GP.SUBJECT_ID\nFROM {table_prefix}CB_GLOBAL_PERMISSIONS GP\nWHERE GP.SUBJECT_ID IN (\n"
                        + SQLUtils.generateParamList(teams.size())
                        + ")";

                    try (PreparedStatement dbStat = dbCon.prepareStatement(sql)) {
                        int paramIndex = 1;

                        for (String team : teams) {
                            dbStat.setString(paramIndex++, team);
                        }

                        try (ResultSet dbResult = dbStat.executeQuery()) {
                            while (dbResult.next()) {
                                String permissionId = dbResult.getString(1);
                                boolean isEnabled = stringToBoolean(dbResult.getString(2));
                                String teamId = dbResult.getString(3);
                                permissions.add(new DmpGlobalPermissionGrant(new DmpGlobalPermission(permissionId, isEnabled), teamId, SMSubjectType.team));
                            }
                        }
                    }
                }
            }

            return permissions;
        } catch (SQLException e) {
            throw new DBCException("Error reading granted global permissions", e);
        }
    }

    /**
     * Port of {@code CBEmbeddedSecurityControllerPro.getGlobalUserPermissions(Connection, String)}.
     * <p>
     * Three-layer resolution: defaults &rarr; teams (allow-wins) &rarr; user.
     */
    public Set<String> getGlobalUserPermissions(Connection dbCon, String userId) throws DBException {
        Set<DmpGlobalPermission> permissionsGrantedToUser = new HashSet<>();

        try (PreparedStatement dbStat = dbCon.prepareStatement(
            "SELECT GP.PERMISSION_ID, GP.IS_ENABLED\nFROM {table_prefix}CB_GLOBAL_PERMISSIONS GP\nWHERE GP.SUBJECT_ID=?\n"
        )) {
            dbStat.setString(1, userId);

            try (ResultSet dbResult = dbStat.executeQuery()) {
                while (dbResult.next()) {
                    String permissionId = dbResult.getString(1);
                    boolean isEnabled = stringToBoolean(dbResult.getString(2));
                    permissionsGrantedToUser.add(new DmpGlobalPermission(permissionId, isEnabled));
                }
            }
        } catch (SQLException e) {
            throw new DBCException("Error reading user's permissions", e);
        }

        Map<String, List<DmpGlobalPermission>> permissionByTeamId = new HashMap<>();

        try (PreparedStatement dbStat = dbCon.prepareStatement(
            "SELECT GP.SUBJECT_ID, GP.PERMISSION_ID, GP.IS_ENABLED\nFROM {table_prefix}CB_GLOBAL_PERMISSIONS GP, {table_prefix}CB_USER_TEAM UR\nWHERE UR.USER_ID=? AND GP.SUBJECT_ID=UR.TEAM_ID\n"
        )) {
            dbStat.setString(1, userId);

            try (ResultSet dbResult = dbStat.executeQuery()) {
                while (dbResult.next()) {
                    String teamId = dbResult.getString(1);
                    String permissionId = dbResult.getString(2);
                    boolean enabled = stringToBoolean(dbResult.getString(3));
                    permissionByTeamId.computeIfAbsent(teamId, k -> new ArrayList<>()).add(new DmpGlobalPermission(permissionId, enabled));
                }
            }
        } catch (SQLException e) {
            throw new DBCException("Error reading user's teams permissions", e);
        }

        Set<String> permissions = new HashSet<>();

        for (DmpGlobalPermission permission : this.getGlobalDefaultPermissions(dbCon)) {
            if (permission.isEnabled()) {
                permissions.add(permission.getId());
            }
        }

        Map<String, DmpGlobalPermission> finalPermissionStateByTeam = new HashMap<>();
        permissionByTeamId.values().stream().flatMap(Collection::stream).forEach(permissionx -> {
            if (finalPermissionStateByTeam.containsKey(permissionx.getId())) {
                if (permissionx.isEnabled()) {
                    finalPermissionStateByTeam.put(permissionx.getId(), permissionx);
                }
            } else {
                finalPermissionStateByTeam.put(permissionx.getId(), permissionx);
            }
        });

        for (DmpGlobalPermission teamPermission : finalPermissionStateByTeam.values()) {
            if (teamPermission.isEnabled()) {
                permissions.add(teamPermission.getId());
            } else {
                permissions.remove(teamPermission.getId());
            }
        }

        for (DmpGlobalPermission userPermission : permissionsGrantedToUser) {
            if (userPermission.isEnabled()) {
                permissions.add(userPermission.getId());
            } else {
                permissions.remove(userPermission.getId());
            }
        }

        return permissions;
    }

    /**
     * Port of {@code CBEmbeddedSecurityControllerPro.getAnonymousUserPermissions()}.
     * <p>
     * Deviation: EE calls {@code super.getAnonymousUserPermissions()} (CE base);
     * our port returns only the global-permissions portion (defaults + anonymous team
     * grants). The CE base is added by the T2 S2 shim.
     */
    public Set<String> getAnonymousUserPermissions(Connection dbCon, String anonymousUserTeam) throws DBException {
        Set<String> anonymousPermissions = new HashSet<>();

        for (DmpGlobalPermission permission : this.getGlobalDefaultPermissions(dbCon)) {
            if (permission.isEnabled()) {
                anonymousPermissions.add(permission.getId());
            }
        }

        for (DmpGlobalPermissionGrant permissionGrant : this.getGrantedGlobalPermissions(dbCon, anonymousUserTeam)) {
            if (permissionGrant.isEnabled()) {
                anonymousPermissions.add(permissionGrant.getPermissionId());
            } else {
                anonymousPermissions.remove(permissionGrant.getPermissionId());
            }
        }

        return anonymousPermissions;
    }

    // ---- private helpers ----

    /**
     * Port of {@code CBEmbeddedSecurityControllerPro.getUserTeamIds(Connection, String)}.
     */
    private List<String> getUserTeamIds(Connection dbCon, String userId) throws DBException {
        List<String> teamIds = new ArrayList<>();
        try (PreparedStatement dbStat = dbCon.prepareStatement(
            "SELECT TEAM_ID FROM {table_prefix}CB_USER_TEAM WHERE USER_ID=?"
        )) {
            dbStat.setString(1, userId);

            try (ResultSet dbResult = dbStat.executeQuery()) {
                while (dbResult.next()) {
                    teamIds.add(dbResult.getString(1));
                }
            }

            return teamIds;
        } catch (SQLException e) {
            throw new DBCException("Error reading user's teams", e);
        }
    }

    /**
     * Our own subject-type lookup (EE uses CBEmbeddedSecurityController.getSubjectType()).
     */
    private SMSubjectType getSubjectType(Connection dbCon, String subjectId) throws DBException {
        try {
            String sqlBuilder = "SELECT SUBJECT_TYPE FROM {table_prefix}CB_AUTH_SUBJECT U WHERE SUBJECT_ID = ?";
            try (var dbStat = dbCon.prepareStatement(sqlBuilder)) {
                dbStat.setString(1, subjectId);
                try (ResultSet dbResult = dbStat.executeQuery()) {
                    if (dbResult.next()) {
                        return SMSubjectType.fromCode(dbResult.getString(1));
                    }
                }
            }
            return null;
        } catch (SQLException e) {
            throw new DBCException("Error reading subject type", e);
        }
    }

    // ---- default synchronisation (port of initialize() sync logic) ----

    /**
     * Port of the default-permission synchronisation from
     * {@code CBEmbeddedSecurityControllerPro.initialize()}.
     * <p>
     * Reads the registry and reconciles against {@code CB_GLOBAL_PERMISSIONS_DEFAULTS}:
     * new permissions are inserted, vanished permissions are flagged DELETED.
     * Called once at bundle startup (from bindWiring).
     * <p>
     * Deviation: EE also calls {@code clearObjectRestrictionInfoTableIfNeeded()} at
     * the end; skipped here (&sect;4.2 &sup1;2).
     */
    public void syncDefaultsIfNeeded(Connection dbCon) throws DBException, SQLException {
        List<DmpGlobalPermission> currentSavedPermissions = this.getGlobalDefaultPermissions(dbCon);
        Map<String, DmpGlobalPermission> currentSavedPermissionsById = currentSavedPermissions.stream()
            .collect(Collectors.toMap(DmpGlobalPermission::getId, Function.identity()));
        Map<String, DmpGlobalPermissionDescriptor> allExistPermissions = DmpGlobalPermissionsRegistry.getInstance().getPermissionsMap();
        List<DmpGlobalPermission> forInsert = new ArrayList<>();

        for (DmpGlobalPermissionDescriptor permissionDescriptor : allExistPermissions.values()) {
            if (!currentSavedPermissionsById.containsKey(permissionDescriptor.getId())) {
                DmpGlobalPermission permission = new DmpGlobalPermission(permissionDescriptor.getId(), permissionDescriptor.enabledByDefault());
                this.modifyIfOldValueFromConfiguration(permission);
                forInsert.add(permission);
            }
        }

        List<DmpGlobalPermission> forDelete = new ArrayList<>();

        for (DmpGlobalPermission savedPermission : currentSavedPermissions) {
            if (!allExistPermissions.containsKey(savedPermission.getId())) {
                log.warn("Unknown permission: " + savedPermission.getId());
                forDelete.add(savedPermission);
            }
        }

        JDBCTransaction txn = new JDBCTransaction(dbCon);

        try {
            try {
                if (!CommonUtils.isEmpty(forDelete)) {
                    String sql = "UPDATE {table_prefix}CB_GLOBAL_PERMISSIONS_DEFAULTS SET DELETED=? WHERE PERMISSION_ID IN ("
                        + SQLUtils.generateParamList(forDelete.size())
                        + ")";

                    try (PreparedStatement dbStat = dbCon.prepareStatement(sql)) {
                        int paramIndex = 1;
                        dbStat.setString(paramIndex++, booleanToString(true));

                        for (DmpGlobalPermission permission : forDelete) {
                            dbStat.setString(paramIndex++, permission.getId());
                        }
                    }
                }

                if (!CommonUtils.isEmpty(forInsert)) {
                    try (PreparedStatement dbStat = dbCon.prepareStatement(
                        "INSERT INTO {table_prefix}CB_GLOBAL_PERMISSIONS_DEFAULTS(PERMISSION_ID,ENABLED_BY_DEFAULT,GRANTED_BY)\nVALUES(?,?,?)\n"
                    )) {
                        for (DmpGlobalPermission permission : forInsert) {
                            dbStat.setString(1, permission.getId());
                            dbStat.setString(2, booleanToString(permission.isEnabled()));
                            dbStat.setString(3, "automatically granted by " + ApplicationRegistry.getInstance().getApplication().getName());
                            dbStat.addBatch();
                        }

                        dbStat.executeBatch();
                    }
                }

                txn.commit();
            } catch (SQLException e) {
                txn.rollback();
                throw e;
            }
        } catch (Throwable t) {
            try {
                txn.close();
            } catch (Throwable suppressed) {
                t.addSuppressed(suppressed);
            }
            throw t;
        }

        txn.close();
    }

    /**
     * Port of {@code CBEmbeddedSecurityControllerPro.modifyIfOldValueFromConfiguration()}.
     * <p>
     * If the legacy config key exists, the default enablement is flipped to match
     * the already-configured CE setting.
     */
    private void modifyIfOldValueFromConfiguration(DmpGlobalPermission permission) {
        DBPPreferenceStore serverPreferenceStore = DBWorkbench.getPlatform().getPreferenceStore();
        String prefKey;
        switch (permission.getId()) {
            case "permission.data-editor.import":
                prefKey = "plugin.data-import.disabled";
                break;
            case "permission.data-editor.copy":
                prefKey = "plugin.data-viewer.disableCopyData";
                break;
            case "permission.data-editor.export":
                prefKey = "plugin.data-viewer.export.disabled";
                break;
            case "permission.data-editor.editing":
                prefKey = "plugin.data-viewer.disableEdit";
                break;
            default:
                return;
        }

        if (serverPreferenceStore.contains(prefKey)) {
            permission.setEnabled(!serverPreferenceStore.getBoolean(prefKey));
        }
    }
}
