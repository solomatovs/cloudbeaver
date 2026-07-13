package org.dmp.ai.mcp.tools;

import java.io.IOException;
import java.io.OutputStream;
import java.io.StringWriter;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBPNamedObject;
import org.jkiss.dbeaver.model.DBUtils;
import org.jkiss.dbeaver.model.ai.AIFunction;
import org.jkiss.dbeaver.model.ai.AIFunctionContext;
import org.jkiss.dbeaver.model.ai.AIFunctionResult;
import org.jkiss.dbeaver.model.ai.AIFunctionType;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.utils.AIUtils;
import org.jkiss.dbeaver.model.exec.DBCExecutionContext;
import org.jkiss.dbeaver.model.exec.output.DBCOutputSeverity;
import org.jkiss.dbeaver.model.exec.output.DBCOutputWriter;
import org.jkiss.dbeaver.model.impl.DataSourceContextProvider;
import org.jkiss.dbeaver.model.runtime.VoidProgressMonitor;
import org.jkiss.dbeaver.model.sql.SQLQuery;
import org.jkiss.dbeaver.model.sql.SQLScriptContext;
import org.jkiss.dbeaver.model.sql.data.SQLQueryDataContainer;
import org.jkiss.dbeaver.model.sql.exec.SQLScriptProcessor;
import org.jkiss.dbeaver.model.sql.parser.SQLIdentifierDetector;
import org.jkiss.dbeaver.model.sql.parser.SQLScriptParser;
import org.jkiss.dbeaver.model.sql.parser.SQLSemanticUtils;
import org.jkiss.dbeaver.model.struct.DBSInstance;
import org.jkiss.dbeaver.model.struct.DBSObject;
import org.jkiss.dbeaver.tools.transfer.IDataTransferConsumer.TransferParameters;
import org.jkiss.dbeaver.tools.transfer.stream.IStreamDataExporter;
import org.jkiss.dbeaver.tools.transfer.stream.StreamConsumerSettings;
import org.jkiss.dbeaver.tools.transfer.stream.StreamTransferConsumer;
import org.jkiss.dbeaver.tools.transfer.stream.exporter.DataExporterCSV;
import org.jkiss.utils.CommonUtils;

public class ExecuteSQLFunction implements AIFunction {
   private static final Log log = Log.getLog(ExecuteSQLFunction.class);
   private static final Map<String, Object> EXPORT_PROPERTIES = Map.of("rowDelimiter", "\n");

   public AIFunctionResult callFunction(AIFunctionContext context, Map<String, Object> parameters) throws DBException {
      AIDatabaseContext aiDatabaseContext = context.getContext();
      if (aiDatabaseContext == null) {
         return new AIFunctionResult(AIFunctionType.INFORMATION, "");
      } else {
         DBPDataSource dataSource = aiDatabaseContext.getExecutionContext().getDataSource();
         String catalog = CommonUtils.toString(parameters.get("catalogName"), null);
         String sqlQuery = CommonUtils.toString(parameters.get("sqlQuery"));
         int maxRows = CommonUtils.toInt(parameters.get("maxRows"), 10);
         if (CommonUtils.isEmptyTrimmed(sqlQuery)) {
            throw new DBException("Parameter 'sqlQuery' not specified");
         } else {
            DBSInstance dbsInstance = dataSource.getAvailableInstances()
               .stream()
               .filter(it -> it.getName().equals(catalog))
               .findFirst()
               .map(DBSInstance.class::cast)
               .orElse(dataSource.getDefaultInstance());
            DBCExecutionContext executionContext = DBUtils.getOrOpenDefaultContext(dbsInstance, false);
            if (!AIUtils.isObjectInScope(aiDatabaseContext, executionContext, dbsInstance)) {
               return new AIFunctionResult(AIFunctionType.INFORMATION, "Database instance '" + dbsInstance.getName() + "' is not in scope. Access restricted.");
            } else {
               List<SQLQuery> scriptElements = SQLScriptParser.parseScript(dataSource, sqlQuery)
                  .stream()
                  .filter(it -> it instanceof SQLQuery)
                  .map(SQLQuery.class::cast)
                  .toList();
               SQLScriptContext scriptContext = new SQLScriptContext(null, () -> executionContext, null, new ExecuteSQLFunction.LogOutputWriter(log), null);
               final StringWriter stringWriter = new StringWriter();
               DataSourceContextProvider dataSourceContextProvider = new DataSourceContextProvider(dataSource);

               for (SQLQuery query : scriptElements) {
                  if (query.getStatement() != null) {
                     AIFunctionResult invalidObjectsMessage = this.verifyObjectsInScope(query, executionContext, aiDatabaseContext);
                     if (invalidObjectsMessage != null) {
                        return invalidObjectsMessage;
                     }
                  }

                  query.setResultSetLimit(0, maxRows);
                  StreamTransferConsumer consumer = new StreamTransferConsumer();
                  SQLQueryDataContainer sqlQueryDataContainer = new SQLQueryDataContainer(dataSourceContextProvider, query, scriptContext, log);
                  IStreamDataExporter streamDataExporter = new DataExporterCSV();
                  consumer.initTransfer(sqlQueryDataContainer, this.prepareSettings(), new TransferParameters(false, false, new OutputStream() {
                     @Override
                     public void write(int b) throws IOException {
                        stringWriter.write(b);
                        stringWriter.flush();
                     }
                  }), streamDataExporter, EXPORT_PROPERTIES, dataSource.getContainer().getProject());
                  SQLScriptProcessor scriptProcessor = new SQLScriptProcessor(executionContext, List.of(query), scriptContext, consumer, log);
                  scriptProcessor.runScript(context.getMonitor());
                  consumer.finishTransfer(context.getMonitor(), false);
               }

               return new AIFunctionResult(AIFunctionType.INFORMATION, stringWriter.toString());
            }
         }
      }
   }

   private AIFunctionResult verifyObjectsInScope(SQLQuery query, DBCExecutionContext executionContext, AIDatabaseContext aiDatabaseContext) throws DBException {
      ExecuteSQLFunction.QueryTablesResolutionResult resolutionResult = this.resolveQueryTables(executionContext, query);
      List<String> messages = new LinkedList<>();

      for (String tableName : resolutionResult.unresolvedObjects) {
         messages.add(tableName + " is not found");
      }

      for (DBSObject object : resolutionResult.resolvedTables) {
         if (!AIUtils.isObjectInScope(aiDatabaseContext, executionContext, object)) {
            messages.add(DBUtils.getFullQualifiedName(executionContext.getDataSource(), new DBPNamedObject[]{object}) + " is out of allowed scope");
         }
      }

      return !messages.isEmpty()
         ? new AIFunctionResult(AIFunctionType.INFORMATION, "SQL query operates with restricted database objects: " + String.join(", ", messages))
         : null;
   }

   private ExecuteSQLFunction.QueryTablesResolutionResult resolveQueryTables(DBCExecutionContext executionContext, SQLQuery query) throws DBException {
      SQLIdentifierDetector identifierDetector = new SQLIdentifierDetector(executionContext.getDataSource().getSQLDialect());
      Set<DBSObject> resolvedObjects = new HashSet<>();
      Set<String> unresolvedObjects = new HashSet<>();
      SQLSemanticUtils.traverseQueryForTableNodes(
         query.getStatement(),
         tableNode -> {
            DBSObject object = SQLSemanticUtils.findObjectForTableNode(
               new VoidProgressMonitor(), executionContext, executionContext.getDataSource(), identifierDetector, tableNode
            );
            if (object == null) {
               unresolvedObjects.add(tableNode.getFullyQualifiedName().toString());
            } else {
               resolvedObjects.add(object);
            }
         }
      );
      return new ExecuteSQLFunction.QueryTablesResolutionResult(resolvedObjects, unresolvedObjects);
   }

   private StreamConsumerSettings prepareSettings() {
      StreamConsumerSettings settings = new StreamConsumerSettings();
      settings.setOutputClipboard(false);
      settings.setOutputEncodingBOM(false);
      return settings;
   }

   private static class LogOutputWriter implements DBCOutputWriter {
      private final Log log;

      private LogOutputWriter(Log log) {
         this.log = log;
      }

      public void println(DBCOutputSeverity severity, String message) {
         if (message != null) {
            this.log.debug("MCP sql execution log: " + message);
         }
      }

      public void flush() {
      }
   }

   static record QueryTablesResolutionResult(Set<DBSObject> resolvedTables, Set<String> unresolvedObjects) {
   }
}
