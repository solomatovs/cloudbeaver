package org.dmp.ai.engine.functions;

import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.AIFunction;
import org.jkiss.dbeaver.model.ai.AIFunctionContext;
import org.jkiss.dbeaver.model.ai.AIFunctionVerifier;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.exec.DBCExecutionContext;
import org.jkiss.dbeaver.model.struct.DBSObject;
import org.jkiss.dbeaver.model.struct.DBSObjectContainer;

public abstract class ListStructNamesFunction implements AIFunction, AIFunctionVerifier {
   public static final Log log = Log.getLog(ListStructNamesFunction.class);

   protected boolean isChildTypeSupported(AIFunctionContext context, Class<? extends DBSObject> type) {
      AIDatabaseContext dbContext = context.getContext();
      DBCExecutionContext executionContext = dbContext == null ? null : dbContext.getExecutionContext();
      if (executionContext != null && executionContext.getDataSource() instanceof DBSObjectContainer oc) {
         try {
            Class<? extends DBSObject> catType = oc.getPrimaryChildType(context.getMonitor());
            if (type.isAssignableFrom(catType)) {
               return true;
            }
         } catch (DBException var8) {
            log.debug(var8);
         }
      }

      return false;
   }
}
