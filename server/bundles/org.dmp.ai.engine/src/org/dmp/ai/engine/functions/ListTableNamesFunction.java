package org.dmp.ai.engine.functions;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import org.jkiss.dbeaver.DBException;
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
   public AIFunctionResult callFunction(AIFunctionContext context, Map<String, Object> parameters) throws DBException {
      AIDatabaseContext aiDatabaseContext = context.getContext();
      if (aiDatabaseContext == null) {
         throw new DBException("No database connection");
      } else {
         DBCExecutionContext executionContext = aiDatabaseContext.getExecutionContext();
         if (!(executionContext.getDataSource() instanceof DBSObjectContainer objectContainer)) {
            throw new DBException("Schemas are not supported by driver");
         } else {
            String catalogName = CommonUtils.toString(parameters.get("catalogName"), null);
            String schemaName = CommonUtils.toString(parameters.get("schemaName"), null);
            Class dsChildType = objectContainer.getPrimaryChildType(context.getMonitor());
            if (DBSEntity.class.isAssignableFrom(dsChildType)) {
               catalogName = null;
               schemaName = null;
            } else if (DBSSchema.class.isAssignableFrom(dsChildType)) {
               catalogName = null;
            }

            DBSObject container = DBUtils.getObjectByPath(context.getMonitor(), executionContext, objectContainer, catalogName, schemaName, null);
            if (container == null) {
               container = objectContainer;
            }

            if (!(container instanceof DBSObjectContainer targetContainer)) {
               throw new DBException("Table container not found in the database");
            } else if (!AIUtils.isObjectInScope(aiDatabaseContext, executionContext, targetContainer)) {
               throw new DBException("Container '" + targetContainer.getName() + "' is not in scope. Access restricted.");
            } else {
               Map<DBSEntityType, List<DBSEntity>> entities = new LinkedHashMap<>();
               Class<? extends DBSObject> childType = targetContainer.getPrimaryChildType(context.getMonitor());
               if (DBSEntity.class.isAssignableFrom(childType)) {
                  for (DBSObject child : CommonUtils.safeCollection(targetContainer.getChildren(context.getMonitor()))) {
                     if (child instanceof DBSEntity) {
                        DBSEntity entity = (DBSEntity)child;
                        if (AIUtils.isObjectInScope(aiDatabaseContext, executionContext, child)) {
                           entities.computeIfAbsent(entity.getEntityType(), dbsEntityType -> new ArrayList<>()).add(entity);
                        }
                     }
                  }
               } else if (DBSObjectContainer.class.isAssignableFrom(childType)) {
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
                     for (DBSObject entity : CommonUtils.safeCollection(childContainer.getChildren(context.getMonitor()))) {
                        if (entity instanceof DBSEntity e && AIUtils.isObjectInScope(aiDatabaseContext, executionContext, entity)) {
                           entities.computeIfAbsent(e.getEntityType(), dbsEntityType -> new ArrayList<>()).add(e);
                        }
                     }
                  }
               }

               if (entities.isEmpty()) {
                  return new AIFunctionResult(AIFunctionType.INFORMATION, "There are no tables in " + objectContainer.getName());
               } else {
                  StringBuilder result = new StringBuilder();

                  for (Entry<DBSEntityType, List<DBSEntity>> e : entities.entrySet()) {
                     result.append(e.getKey().getName()).append(" names:");
                     List<DBSEntity> value = e.getValue();

                     for (int i = 0; i < value.size(); i++) {
                        if (i > 0) {
                           result.append(',');
                        }

                        result.append(DBUtils.getQuotedIdentifier((DBSObject)value.get(i)));
                     }

                     result.append("\n");
                  }

                  return new AIFunctionResult(AIFunctionType.INFORMATION, result.toString());
               }
            }
         }
      }
   }
}
