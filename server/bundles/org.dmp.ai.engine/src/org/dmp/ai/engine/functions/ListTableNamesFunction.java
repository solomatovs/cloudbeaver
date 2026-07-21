package org.dmp.ai.engine.functions;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBPEvaluationContext;
import org.jkiss.dbeaver.model.DBUtils;
import org.jkiss.dbeaver.model.ai.AIFunction;
import org.jkiss.dbeaver.model.ai.AIFunctionContext;
import org.jkiss.dbeaver.model.ai.AIFunctionResult;
import org.jkiss.dbeaver.model.ai.AIFunctionType;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.utils.AIUtils;
import org.jkiss.dbeaver.model.exec.DBCExecutionContext;
import org.jkiss.dbeaver.model.struct.DBSEntity;
import org.jkiss.dbeaver.model.struct.DBSEntityType;
import org.jkiss.dbeaver.model.struct.DBSObject;
import org.jkiss.dbeaver.model.struct.DBSObjectContainer;
import org.jkiss.dbeaver.model.struct.rdb.DBSSchema;
import org.jkiss.utils.CommonUtils;

public class ListTableNamesFunction implements AIFunction {
   private static final Log log = Log.getLog(ListTableNamesFunction.class);

   public AIFunctionResult callFunction(AIFunctionContext context, Map<String, Object> parameters) throws DBException {
      AIDatabaseContext aiDatabaseContext = context.getContext();
      if (aiDatabaseContext == null) {
         throw new DBException("No database connection");
      }
      DBCExecutionContext executionContext = aiDatabaseContext.getExecutionContext();
      DBPDataSource dataSource = executionContext.getDataSource();
      if (!(dataSource instanceof DBSObjectContainer objectContainer)) {
         throw new DBException("Schemas are not supported by driver");
      }

      String catalogName = CommonUtils.toString(parameters.get("catalogName"), null);
      // LLM may send either plural (schemaNames) or singular (schemaName)
      String schemaNamesParam = CommonUtils.toString(parameters.get("schemaNames"), null);
      if (CommonUtils.isEmpty(schemaNamesParam)) {
         schemaNamesParam = CommonUtils.toString(parameters.get("schemaName"), null);
      }

      Class<? extends DBSObject> dsChildType = objectContainer.getPrimaryChildType(context.getMonitor());
      if (DBSEntity.class.isAssignableFrom(dsChildType)) {
         // Ignore catalog and schema. LLM may hallucinate
         catalogName = null;
         schemaNamesParam = null;
      } else if (DBSSchema.class.isAssignableFrom(dsChildType)) {
         // Ignore schema. LLM may hallucinate
         catalogName = null;
      }

      String[] schemaNames;
      if (CommonUtils.isEmpty(schemaNamesParam)) {
         schemaNames = new String[] { "" };
      } else {
         schemaNames = schemaNamesParam.split(",");
      }

      Map<DBSEntityType, List<DBSEntity>> allEntities = new LinkedHashMap<>();
      List<String> errors = new ArrayList<>();

      for (String schemaName : schemaNames) {
         DBSObject container = DBUtils.getObjectByPath(
             context.getMonitor(), executionContext,
             objectContainer, catalogName, schemaName, null);
         if (container == null) {
            container = objectContainer;
         }
         if (!(container instanceof DBSObjectContainer targetContainer)) {
            continue;
         }
         if (!AIUtils.isObjectInScope(aiDatabaseContext, executionContext, targetContainer)) {
            continue;
         }

         Class<? extends DBSObject> childType = targetContainer.getPrimaryChildType(context.getMonitor());
         if (DBSEntity.class.isAssignableFrom(childType)) {
            // Container directly contains entities — collect them
            collectTables(targetContainer, context, aiDatabaseContext, executionContext, allEntities);
         } else if (DBSObjectContainer.class.isAssignableFrom(childType)) {
            // Container contains sub-containers (catalogs/schemas) — walk them
            for (DBSObject child : CommonUtils.safeCollection(targetContainer.getChildren(context.getMonitor()))) {
               if (!(child instanceof DBSObjectContainer childContainer)) {
                  continue;
               }
               if (!AIUtils.isObjectInScope(aiDatabaseContext, executionContext, child)) {
                  continue;
               }
               Class<? extends DBSObject> subChildType = childContainer.getPrimaryChildType(context.getMonitor());
               if (!DBSEntity.class.isAssignableFrom(subChildType)) {
                  continue;
               }
               try {
                  collectTables(childContainer, context, aiDatabaseContext, executionContext, allEntities);
               } catch (DBException e) {
                  errors.add("Failed to load tables from " + childContainer.getName() + ": " + e.getMessage());
               }
            }
         }
      }

      if (allEntities.isEmpty() && errors.isEmpty()) {
         return new AIFunctionResult(AIFunctionType.INFORMATION, "There are no tables in " + objectContainer.getName());
      }

      StringBuilder result = new StringBuilder();
      for (Entry<DBSEntityType, List<DBSEntity>> e : allEntities.entrySet()) {
         result.append(e.getKey().getName()).append(" names:");
         List<DBSEntity> value = e.getValue();
         for (int i = 0; i < value.size(); i++) {
            if (i > 0) {
               result.append(',');
            }
            result.append(DBUtils.getObjectFullName(dataSource, value.get(i), DBPEvaluationContext.DML));
         }
         result.append("\n");
      }
      if (!errors.isEmpty()) {
         result.append("Errors:\n");
         for (String err : errors) {
            result.append("- ").append(err).append("\n");
         }
      }
      return new AIFunctionResult(AIFunctionType.INFORMATION, result.toString());
   }

   private void collectTables(
       DBSObjectContainer container,
       AIFunctionContext context,
       AIDatabaseContext aiDatabaseContext,
       DBCExecutionContext executionContext,
       Map<DBSEntityType, List<DBSEntity>> result) throws DBException {
      for (DBSObject child : CommonUtils.safeCollection(container.getChildren(context.getMonitor()))) {
         if (!(child instanceof DBSEntity entity)) {
            continue;
         }
         if (!AIUtils.isObjectInScope(aiDatabaseContext, executionContext, child)) {
            continue;
         }
         result.computeIfAbsent(entity.getEntityType(), dbsEntityType -> new ArrayList<>()).add(entity);
      }
   }
}
