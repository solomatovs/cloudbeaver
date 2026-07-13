package org.dmp.service.ai.model.functions;

import org.dmp.ai.engine.AIUtilsPro;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.AIFunctionContext;
import org.jkiss.dbeaver.model.ai.AIFunctionDescriptor;
import org.jkiss.dbeaver.model.ai.AIFunctionParameter;
import org.jkiss.dbeaver.model.ai.AIFunctionParameterTransformer;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.navigator.DBNDatabaseNode;
import org.jkiss.dbeaver.model.navigator.DBNUtils;
import org.jkiss.dbeaver.model.struct.DBSDataContainer;
import org.jkiss.utils.CommonUtils;

public class WebAIParamTransformerObjectNameToNodePath implements AIFunctionParameterTransformer {
   public Object transformParameter(
      AIDatabaseContext databaseContext, AIFunctionContext context, AIFunctionDescriptor function, AIFunctionParameter parameter, Object value
   ) throws DBException {
      String objectName = CommonUtils.toString(value);
      if (CommonUtils.isEmpty(objectName)) {
         throw new DBException("Entity ID parameter is required");
      } else {
         DBSDataContainer object = AIUtilsPro.findTableInContext(context, objectName);
         if (object.getDataSource() == null) {
            throw new DBException("Data source required for function call: " + object.getName());
         } else {
            DBNDatabaseNode node = DBNUtils.getNodeByObject(context.getMonitor(), object, false);
            if (node == null) {
               throw new DBException("Cannot find node for: " + object.getName());
            } else {
               return node.getNodeUri();
            }
         }
      }
   }
}
