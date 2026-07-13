package org.dmp.ai.engine.functions;

import org.dmp.ai.engine.AIUtilsPro;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.Map.Entry;
import java.util.stream.Collectors;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBUtils;
import org.jkiss.dbeaver.model.ai.AIFunction;
import org.jkiss.dbeaver.model.ai.AIFunctionContext;
import org.jkiss.dbeaver.model.ai.AIFunctionResult;
import org.jkiss.dbeaver.model.ai.AIFunctionType;
import org.jkiss.dbeaver.model.ai.AISchemaGenerationOptions;
import org.jkiss.dbeaver.model.ai.AISchemaGenerator;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.impl.AISchemaGeneratorImpl;
import org.jkiss.dbeaver.model.ai.utils.AIUtils;
import org.jkiss.dbeaver.model.exec.DBCExecutionContext;
import org.jkiss.dbeaver.model.struct.DBSEntity;
import org.jkiss.dbeaver.model.struct.DBSObject;
import org.jkiss.dbeaver.model.struct.DBSObjectContainer;
import org.jkiss.utils.CommonUtils;

public class GetTableDetailsFunction implements AIFunction {
   private static final Log log = Log.getLog(GetTableDetailsFunction.class);

   public AIFunctionResult callFunction(AIFunctionContext context, Map<String, Object> parameters) throws DBException {
      AIDatabaseContext aiDatabaseContext = context.getContext();
      if (aiDatabaseContext == null) {
         throw new DBException("No database connection");
      } else {
         DBCExecutionContext executionContext = aiDatabaseContext.getExecutionContext();
         DBPDataSource dataSource = executionContext.getDataSource();
         if (!(dataSource instanceof DBSObjectContainer)) {
            throw new DBException("Tables are not supported by driver");
         } else {
            String tableNamesString = CommonUtils.toString(parameters.get("tableNames"), null);
            Set<String> tableNames = tableNamesString == null
               ? Set.of()
               : Arrays.stream(tableNamesString.split(",")).map(n -> DBUtils.getUnQuotedIdentifier(dataSource, n.trim())).collect(Collectors.toSet());
            Map<String, Object> tableMap = new LinkedHashMap<>();

            for (String tableName : tableNames) {
               try {
                  DBSObject table = AIUtilsPro.findTableInContext(context, tableName);
                  if (AIUtils.isObjectInScope(aiDatabaseContext, executionContext, table)) {
                     tableMap.put(tableName, table);
                  } else {
                     tableMap.put(tableName, "Access was restricted");
                  }
               } catch (DBException var12) {
                  tableMap.put(tableName, var12.getMessage());
               }
            }

            String ddl = generateTableDDL(context, parameters, tableMap);
            return new AIFunctionResult(AIFunctionType.INFORMATION, ddl);
         }
      }
   }

   private static String generateTableDDL(AIFunctionContext context, Map<String, Object> parameters, Map<String, Object> tableMap) throws DBException {
      Set<DBSObjectContainer> ocList = new LinkedHashSet<>();

      for (Entry<String, Object> tee : tableMap.entrySet()) {
         Object sendReferences = tee.getValue();
         if (sendReferences instanceof DBSEntity) {
            DBSEntity entity = (DBSEntity)sendReferences;
            if (entity.getParentObject() instanceof DBSObjectContainer container) {
               ocList.add(container);
            }
         }
      }

      for (DBSObjectContainer oc : ocList) {
         try {
            oc.cacheStructure(context.getMonitor(), 7);
         } catch (DBException var17) {
            log.debug("Error caching metadata in " + oc, var17);
         }
      }

      AISchemaGenerator schemaGenerator = new AISchemaGeneratorImpl();
      boolean sendConstraints = CommonUtils.toBoolean(parameters.get("ddlConstraints"));
      boolean sendIndexes = CommonUtils.toBoolean(parameters.get("ddlIndexes"));
      boolean sendComments = CommonUtils.toBoolean(parameters.get("ddlComments"));
      boolean sendReferences = CommonUtils.toBoolean(parameters.get("ddlReferences"));
      boolean fullDDL = context.getPrompt().hasFeature("fullDDL");
      AISchemaGenerationOptions options = AISchemaGenerationOptions.builder()
         .withSendColumnTypes(true)
         .withSendForeignKeys(sendConstraints)
         .withSendConstraints(sendConstraints)
         .withSendObjectComment(sendComments)
         .withSendIndexes(sendIndexes)
         .withSendFullDDL(fullDDL)
         .withSendReferences(sendReferences)
         .withUseFQN(true)
         .build();
      DBCExecutionContext executionContext = context.getContext() == null ? null : context.getContext().getExecutionContext();
      StringJoiner c = new StringJoiner("\n");

      for (Entry<String, Object> teex : tableMap.entrySet()) {
         if (teex.getValue() instanceof DBSEntity entity) {
            c.add(schemaGenerator.generateSchema(context.getMonitor(), executionContext, options, entity));
         } else {
            c.add("Table '" + teex.getKey() + "' not resolved: " + teex.getValue());
         }
      }

      return c.toString();
   }
}
