/*
 * DMP CSV Import service.
 */
package org.dmp.service.csv.impl;

import io.cloudbeaver.DBWebException;
import io.cloudbeaver.model.WebConnectionInfo;
import io.cloudbeaver.model.session.WebSession;
import io.cloudbeaver.service.sql.WebSQLContextInfo;
import io.cloudbeaver.service.sql.WebSQLProcessor;
import io.cloudbeaver.service.sql.WebSQLResultsInfo;
import io.cloudbeaver.service.sql.WebServiceBindingSQL;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.DBPEvaluationContext;
import org.jkiss.dbeaver.model.DBUtils;
import org.jkiss.dbeaver.model.navigator.DBNDatabaseItem;
import org.jkiss.dbeaver.model.navigator.DBNNode;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.struct.DBSDataContainer;
import org.jkiss.dbeaver.model.struct.DBSDataManipulator;
import org.jkiss.dbeaver.model.struct.DBSEntity;
import org.jkiss.dbeaver.model.struct.DBSObject;
import org.jkiss.dbeaver.model.struct.DBSObjectContainer;
import org.jkiss.utils.CommonUtils;

import java.io.InputStream;

/**
 * Runs the confirmed import on the upload thread, consuming the still-open
 * request body. The sink is chosen by the connection's provider: postgres COPY
 * or clickhouse streaming insert — both take the raw stream with no temp copy.
 * Other databases keep using the "CSV (auto-detect)" processor in the data grid.
 */
final class DmpCsvStreamImport {

    private DmpCsvStreamImport() {
    }

    static DmpCsvImportTarget targetFor(String providerId) throws DBWebException {
        return switch (providerId) {
            case DmpCsvPostgresTarget.PROVIDER_ID -> new DmpCsvPostgresTarget();
            case DmpCsvClickHouseTarget.PROVIDER_ID -> new DmpCsvClickHouseTarget();
            default -> throw new DBWebException(
                "Streamed CSV import is supported only for PostgreSQL and ClickHouse connections."
                    + " For other databases use the 'CSV (auto-detect)' processor in the data grid.");
        };
    }

    /** Default CREATE TABLE template shown in the dialog (by upload 'provider' param). */
    static String defaultDdlTemplate(String providerId) {
        return DmpCsvClickHouseTarget.PROVIDER_ID.equals(providerId)
            ? DmpCsvClickHouseTarget.DEFAULT_DDL_TEMPLATE
            : DmpCsvPostgresTarget.DEFAULT_DDL_TEMPLATE;
    }

    static String run(
        WebSession session,
        DmpCsvStreamRegistry.Decision decision,
        InputStream stream
    ) throws Exception {
        DBRProgressMonitor monitor = session.getProgressMonitor();
        DmpCsvImportSettings settings = new DmpCsvImportSettings(decision.settings());

        WebConnectionInfo webConnectionInfo = session
            .getAccessibleProjectById(decision.projectId())
            .getWebConnectionInfo(decision.connectionId());

        String providerId = webConnectionInfo.getDataSourceContainer().getDriver().getProviderId();
        DmpCsvImportTarget target = targetFor(providerId);

        boolean newTable = !CommonUtils.isEmpty(decision.schemaNodePath());
        long rows;
        if (newTable) {
            DBSObjectContainer schema = resolveSchema(monitor, session, decision.schemaNodePath());
            String template = CommonUtils.isEmpty(decision.ddlTemplate())
                ? target.defaultDdlTemplate()
                : decision.ddlTemplate();
            String ddl = DmpCsvDdlTemplate.render(
                template,
                DBUtils.getObjectFullName(schema, DBPEvaluationContext.DDL),
                decision.tableName(),
                settings.getColumns(),
                target::quoteIdent
            );
            rows = target.importNewTable(monitor, schema, decision.tableName(), ddl, settings, stream);
        } else {
            WebSQLProcessor processor = WebServiceBindingSQL.getSQLProcessor(webConnectionInfo);
            WebSQLContextInfo sqlContext = processor.getContext(decision.contextId());
            if (sqlContext == null) {
                throw new DBWebException("Context is empty");
            }
            WebSQLResultsInfo results = sqlContext.getResults(decision.resultsId());
            DBSDataContainer dataContainer = results.getDataContainer();
            if (!(dataContainer instanceof DBSEntity entity)) {
                throw new DBWebException("Import is possible only into a table data container");
            }
            if (!(dataContainer instanceof DBSDataManipulator)) {
                throw new DBWebException("Target table is read-only");
            }
            rows = target.importExisting(monitor, entity, settings, stream);
        }
        return rows + " row(s) imported";
    }

    private static DBSObjectContainer resolveSchema(
        DBRProgressMonitor monitor,
        WebSession session,
        String schemaNodePath
    ) throws DBException {
        DBNNode node = session.getNavigatorModelOrThrow().getNodeByPath(monitor, schemaNodePath);
        if (node == null) {
            throw new DBWebException("Schema node '" + schemaNodePath + "' not found");
        }
        if (!(node instanceof DBNDatabaseItem item)) {
            throw new DBWebException("Node '" + schemaNodePath + "' is not a database item");
        }
        DBSObject object = item.getObject();
        if (!(object instanceof DBSObjectContainer container)) {
            throw new DBWebException("Node '" + schemaNodePath + "' is not a schema container");
        }
        return container;
    }
}
