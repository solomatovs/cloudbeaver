/*
 * DMP CSV Import service.
 */
package org.dmp.service.csv.impl;

import io.cloudbeaver.DBWebException;
import io.cloudbeaver.model.WebAsyncTaskInfo;
import io.cloudbeaver.model.session.WebAsyncTaskProcessor;
import io.cloudbeaver.model.session.WebSession;
import org.dmp.service.csv.DBWServiceDmpCsv;
import org.jkiss.code.NotNull;
import org.jkiss.code.Nullable;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.utils.CommonUtils;

import java.lang.reflect.InvocationTargetException;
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
        @Nullable String tableName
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

        DmpCsvStreamRegistry.Decision decision = new DmpCsvStreamRegistry.Decision(
            settings, projectId, connectionId, contextId, resultsId, schemaNodePath, tableName);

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
}
