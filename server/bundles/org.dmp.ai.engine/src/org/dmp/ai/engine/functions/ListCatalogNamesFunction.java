package org.dmp.ai.engine.functions;

import java.util.List;
import java.util.Map;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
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
import org.jkiss.dbeaver.model.struct.DBSObjectContainer;
import org.jkiss.dbeaver.model.struct.rdb.DBSCatalog;
import org.jkiss.utils.CommonUtils;

public class ListCatalogNamesFunction extends ListStructNamesFunction {
   public static final Log log = Log.getLog(ListCatalogNamesFunction.class);

   public AIFunctionResult callFunction(AIFunctionContext context, Map<String, Object> parameters) throws DBException {
      AIDatabaseContext aiDatabaseContext = context.getContext();
      if (aiDatabaseContext == null) {
         return new AIFunctionResult(AIFunctionType.INFORMATION, "No database connection");
      } else {
         DBCExecutionContext executionContext = aiDatabaseContext.getExecutionContext();
         DBPDataSource dataSource = executionContext.getDataSource();
         DBPDataSourceInfo info = dataSource.getInfo();
         if (info.getCatalogTerm() != null && dataSource instanceof DBSObjectContainer objectContainer) {
            List<String> catalogIdentifiers = CommonUtils.safeCollection(objectContainer.getChildren(context.getMonitor())).stream().filter(c -> {
               if (c instanceof DBSCatalog catalog && AIUtils.isCatalogInScope(aiDatabaseContext, executionContext, catalog)) {
                  return true;
               }

               return false;
            }).map(c -> DBUtils.getObjectFullName(c, DBPEvaluationContext.DDL)).toList();
            return catalogIdentifiers.isEmpty()
               ? new AIFunctionResult(AIFunctionType.INFORMATION, "No catalogs in the database or catalogs are not supported")
               : new AIFunctionResult(AIFunctionType.INFORMATION, String.join(",", catalogIdentifiers));
         } else {
            return new AIFunctionResult(AIFunctionType.INFORMATION, "Catalogs are not supported by driver");
         }
      }
   }

   public FunctionState getFunctionState(AIFunctionContext context, AIFunctionDescriptor function) {
      return this.isChildTypeSupported(context, DBSCatalog.class) ? FunctionState.APPLICABLE : FunctionState.NOT_APPLICABLE;
   }
}
