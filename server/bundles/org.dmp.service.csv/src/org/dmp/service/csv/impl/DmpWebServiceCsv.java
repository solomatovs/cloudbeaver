/*
 * DMP CSV Import service.
 */
package org.dmp.service.csv.impl;

import io.cloudbeaver.DBWConstants;
import io.cloudbeaver.DBWebException;
import io.cloudbeaver.model.WebAsyncTaskInfo;
import io.cloudbeaver.model.session.WebAsyncTaskProcessor;
import io.cloudbeaver.model.session.WebSession;
import io.cloudbeaver.server.WebAppUtils;
import io.cloudbeaver.service.security.EmbeddedSecurityControllerFactory;
import io.cloudbeaver.service.security.db.CBDatabase;
import org.dmp.service.csv.DBWServiceDmpCsv;
import org.dmp.sm.permissions.DmpGlobalPermissionsController;
import org.jkiss.code.NotNull;
import org.jkiss.code.Nullable;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.utils.CommonUtils;

import java.lang.reflect.InvocationTargetException;
import java.sql.Connection;
import java.util.Map;
import java.util.concurrent.ExecutionException;

/**
 * The mutation only delivers the user's decision to the parked upload request
 * (which still holds the unread file body) and then waits for its result — the
 * data never leaves that single request.
 */
public class DmpWebServiceCsv implements DBWServiceDmpCsv {

    private static final Log log = Log.getLog(DmpWebServiceCsv.class);

    @NotNull
    @Override
    public WebAsyncTaskInfo asyncImport(
        @NotNull WebSession webSession,
        @NotNull String projectId,
        @NotNull String connectionId,
        @NotNull String uploadId,
        @NotNull Map<String, Object> settings,
        @Nullable String contextId,
        @Nullable String resultsId,
        @Nullable String schemaNodePath,
        @Nullable String tableName,
        @Nullable String ddlTemplate
    ) throws DBWebException {
        DmpCsvStreamRegistry.Upload upload = DmpCsvStreamRegistry.require(webSession, uploadId);

        boolean newTable = !CommonUtils.isEmpty(schemaNodePath);
        if (newTable == !CommonUtils.isEmpty(resultsId)) {
            throw new DBWebException(
                "Specify either contextId+resultsId (existing table) or schemaNodePath+tableName (new table)");
        }
        if (newTable && CommonUtils.isEmpty(tableName)) {
            throw new DBWebException("tableName is required for a new table import");
        }
        // creating a table is DDL: on top of the import permission (checked by the
        // upload servlet) the new-table mode requires the script execution grant
        if (newTable && !hasScriptExecutePermission(webSession)) {
            throw new DBWebException(
                "Import into a new table requires the 'SQL script execution' permission");
        }

        DmpCsvStreamRegistry.Decision decision = new DmpCsvStreamRegistry.Decision(
            settings, projectId, connectionId, contextId, resultsId, schemaNodePath, tableName, ddlTemplate);

        if (!upload.decision().complete(decision)) {
            throw new DBWebException("This upload was already confirmed");
        }
        log.info("DMP CSV import confirmed: [user=" + webSession.getUserId() + ", newTable=" + newTable + "]");

        WebAsyncTaskProcessor<String> runnable = new WebAsyncTaskProcessor<>() {
            @Override
            public void run(@NotNull DBRProgressMonitor monitor) throws InvocationTargetException {
                monitor.beginTask("DMP CSV import", 1);
                try {
                    result = upload.result().get();
                } catch (ExecutionException e) {
                    throw new InvocationTargetException(e.getCause() != null ? e.getCause() : e);
                } catch (Throwable e) {
                    throw new InvocationTargetException(e);
                } finally {
                    monitor.done();
                }
            }
        };
        return webSession.createAndRunAsyncTask("DMP CSV import", runnable);
    }

    /**
     * DMP global permission check (the stock WebSession.hasGlobalPermission is a
     * CE stub): admins pass, other subjects need the granted/default
     * permission.sql.script.execution from the DMP permission store. Fails closed.
     */
    private static boolean hasScriptExecutePermission(WebSession session) {
        try {
            if (session.getSessionPermissions().contains(DBWConstants.PERMISSION_ADMIN)) {
                return true;
            }
            CBDatabase db = EmbeddedSecurityControllerFactory.getDbInstance();
            if (db == null) {
                log.warn("DMP CSV import: internal database is not initialized, denying DDL");
                return false;
            }
            DmpGlobalPermissionsController controller = new DmpGlobalPermissionsController();
            try (Connection dbCon = db.openConnection()) {
                String userId = session.getUserId();
                if (userId == null || session.getUser() == null) {
                    String anonymousTeam =
                        WebAppUtils.getWebApplication().getAppConfiguration().getAnonymousUserTeam();
                    return controller.getAnonymousUserPermissions(dbCon, anonymousTeam)
                        .contains(DBWConstants.GLOBAL_PERMISSION_SCRIPT_EXECUTE);
                }
                return controller.getGlobalUserPermissions(dbCon, userId)
                    .contains(DBWConstants.GLOBAL_PERMISSION_SCRIPT_EXECUTE);
            }
        } catch (Exception e) {
            log.warn("DMP CSV import: script execution permission check failed, denying DDL", e);
            return false;
        }
    }
}
