/*
 * DMP CSV Import service.
 */
package org.dmp.service.csv;

import io.cloudbeaver.DBWebException;
import io.cloudbeaver.WebAction;
import io.cloudbeaver.model.WebAsyncTaskInfo;
import io.cloudbeaver.model.session.WebSession;
import io.cloudbeaver.service.DBWService;
import org.jkiss.code.NotNull;
import org.jkiss.code.Nullable;

import java.util.Map;

/**
 * CSV import driven by the DMP analyzer settings (single streaming request).
 */
public interface DBWServiceDmpCsv extends DBWService {

    @WebAction
    @NotNull
    WebAsyncTaskInfo asyncImport(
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
    ) throws DBWebException;
}
