package org.dmp.ai.engine.functions;

import java.util.List;
import java.util.Map;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBPDataSourceInfo;
import org.jkiss.dbeaver.model.DBPEvaluationContext;
import org.jkiss.dbeaver.model.DBUtils;
import org.jkiss.dbeaver.model.ai.AIFunctionContext;
import org.jkiss.dbeaver.model.ai.AIFunctionDescriptor;
import org.jkiss.dbeaver.model.ai.AIFunctionResult;
import org.jkiss.dbeaver.model.ai.AIFunctionType;
import org.jkiss.dbeaver.model.ai.AIFunctionVerifier.FunctionState;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.utils.AIUtils;
import org.jkiss.dbeaver.model.exec.DBCExecutionContext;
import org.jkiss.dbeaver.model.exec.DBCExecutionContextDefaults;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.struct.DBSObject;
import org.jkiss.dbeaver.model.struct.DBSObjectContainer;
import org.jkiss.dbeaver.model.struct.rdb.DBSCatalog;
import org.jkiss.dbeaver.model.struct.rdb.DBSSchema;
import org.jkiss.utils.CommonUtils;

public class ListSchemaNamesFunction extends ListStructNamesFunction {
   public AIFunctionResult callFunction(AIFunctionContext context, Map<String, Object> parameters) throws DBException {
      AIDatabaseContext aiDatabaseContext = context.getContext();
      if (aiDatabaseContext == null) {
         throw new DBException("No database connection");
      } else {
         DBCExecutionContext executionContext = aiDatabaseContext.getExecutionContext();
         DBPDataSource dataSource = executionContext.getDataSource();
         DBPDataSourceInfo info = dataSource.getInfo();
         if (info.getSchemaTerm() != null && dataSource instanceof DBSObjectContainer objectContainer) {
            DBRProgressMonitor monitor = context.getMonitor();
            String catalogName = CommonUtils.toString(parameters.get("catalogName"), null);
            if (!CommonUtils.isEmpty(catalogName)) {
               if (!(DBUtils.getObjectByPath(monitor, executionContext, objectContainer, catalogName, null, null, true) instanceof DBSObjectContainer coc)) {
                  throw new DBException("Catalog '" + catalogName + "' is not an object container");
               }

               objectContainer = coc;
            } else {
               DBCExecutionContextDefaults<?, ?> contextDefaults = executionContext.getContextDefaults();
               if (contextDefaults != null) {
                  DBSCatalog defaultCatalog = contextDefaults.getDefaultCatalog();
                  if (defaultCatalog instanceof DBSObjectContainer) {
                     objectContainer = defaultCatalog;
                  }
               }
            }

            if (!DBSSchema.class.isAssignableFrom(objectContainer.getPrimaryChildType(monitor))) {
               throw new DBException("Driver doesn't support schemas");
            } else if (!AIUtils.isObjectInScope(aiDatabaseContext, executionContext, objectContainer)) {
               throw new DBException("Container '" + objectContainer.getName() + "' is not in scope. Access restricted.");
            } else {
               List<String> schemaIdentifiers = CommonUtils.safeCollection(objectContainer.getChildren(monitor)).stream().filter(c -> {
                  if (c instanceof DBSSchema schema && AIUtils.isSchemaInScope(aiDatabaseContext, executionContext, schema)) {
                     return true;
                  }

                  return false;
               }).map(c -> DBUtils.getObjectFullName(c, DBPEvaluationContext.DDL)).toList();
               return schemaIdentifiers.isEmpty()
                  ? new AIFunctionResult(AIFunctionType.INFORMATION, "There are no schemas in " + objectContainer.getName())
                  : new AIFunctionResult(AIFunctionType.INFORMATION, String.join(",", schemaIdentifiers));
            }
         } else {
            throw new DBException("Schemas are not supported by driver");
         }
      }
   }

   public FunctionState getFunctionState(AIFunctionContext context, AIFunctionDescriptor function) {
      AIDatabaseContext dbContext = context.getContext();
      DBCExecutionContext executionContext = dbContext == null ? null : dbContext.getExecutionContext();
      if (executionContext != null && executionContext.getDataSource() instanceof DBSObjectContainer oc) {
         try {
            Class<? extends DBSObject> catType = oc.getPrimaryChildType(context.getMonitor());
            if (DBSSchema.class.isAssignableFrom(catType)) {
               return FunctionState.APPLICABLE;
            }

            if (DBSCatalog.class.isAssignableFrom(catType)) {
               DBCExecutionContextDefaults<?, ?> contextDefaults = executionContext.getContextDefaults();
               if (contextDefaults != null) {
                  DBSCatalog catalog = contextDefaults.getDefaultCatalog();
                  if (catalog != null) {
                     Class<? extends DBSObject> cct = catalog.getPrimaryChildType(context.getMonitor());
                     if (DBSSchema.class.isAssignableFrom(cct)) {
                        return FunctionState.APPLICABLE;
                     }
                  }
               }
            }
         } catch (DBException var11) {
            log.debug(var11);
         }
      }

      return FunctionState.NOT_APPLICABLE;
   }
}
