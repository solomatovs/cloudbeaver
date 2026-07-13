package org.dmp.ai.mcp.tools;

import java.util.Map;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.DBPDataSourceInfo;
import org.jkiss.dbeaver.model.ai.AIFunction;
import org.jkiss.dbeaver.model.ai.AIFunctionContext;
import org.jkiss.dbeaver.model.ai.AIFunctionResult;
import org.jkiss.dbeaver.model.ai.AIFunctionType;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;

public class GetDatasourceInfoFunction implements AIFunction {
   public AIFunctionResult callFunction(AIFunctionContext context, Map<String, Object> parameters) throws DBException {
      AIDatabaseContext aiDatabaseContext = context.getContext();
      if (aiDatabaseContext == null) {
         return new AIFunctionResult(AIFunctionType.INFORMATION, "");
      } else {
         DBPDataSourceInfo info = aiDatabaseContext.getExecutionContext().getDataSource().getInfo();
         String responseText = "Database Driver: %s %s\nSupports Catalogs: %s\nSupports Schemas: %s\n"
            .formatted(info.getDriverName(), info.getDriverVersion(), info.getCatalogTerm() != null, info.getSchemaTerm() != null);
         return new AIFunctionResult(AIFunctionType.INFORMATION, responseText);
      }
   }
}
