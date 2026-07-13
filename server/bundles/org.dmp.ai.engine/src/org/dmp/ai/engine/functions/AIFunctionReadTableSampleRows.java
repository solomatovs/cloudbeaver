package org.dmp.ai.engine.functions;

import org.dmp.ai.engine.AIUtilsPro;
import org.dmp.ai.engine.impl.SampleDataProvider;
import java.util.Map;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.AIFunction;
import org.jkiss.dbeaver.model.ai.AIFunctionContext;
import org.jkiss.dbeaver.model.ai.AIFunctionResult;
import org.jkiss.dbeaver.model.ai.AIFunctionType;
import org.jkiss.dbeaver.model.data.json.JSONUtils;
import org.jkiss.dbeaver.model.preferences.DBPPreferenceStore;
import org.jkiss.dbeaver.model.struct.DBSDataContainer;
import org.jkiss.dbeaver.runtime.DBWorkbench;
import org.jkiss.utils.CommonUtils;

public class AIFunctionReadTableSampleRows implements AIFunction {
   private static final Log log = Log.getLog(AIFunctionReadTableSampleRows.class);
   public static final String PARAM_TABLE = "table";
   public static final String PARAM_LIMIT = "rowCount";

   public AIFunctionResult callFunction(AIFunctionContext context, Map<String, Object> parameters) throws DBException {
      String tableName = JSONUtils.getString(parameters, "table");
      if (CommonUtils.isEmpty(tableName)) {
         throw new DBException("Table name parameter is missing");
      } else {
         DBPPreferenceStore preferenceStore = DBWorkbench.getPlatform().getPreferenceStore();
         int defaultRowsCount = preferenceStore.getInt("ai.sampleRowsCount");
         int maxRowsCount = preferenceStore.getInt("ai.maxSampleRowsCount");
         int requestedRowCount = CommonUtils.toInt(parameters.get("rowCount"), defaultRowsCount);
         boolean reducedByUserLimit = requestedRowCount > maxRowsCount;
         int rowCount = requestedRowCount;
         if (reducedByUserLimit) {
            rowCount = maxRowsCount;
         }

         DBSDataContainer table = AIUtilsPro.findTableInContext(context, tableName);
         String result = new SampleDataProvider().getSampleData(context.getMonitor(), table, rowCount);
         if (CommonUtils.isEmpty(result)) {
            result = "There is no sample data for table '" + tableName + "'. Don't try to get for it again.";
         }

         if (reducedByUserLimit) {
            result = result
               + " Requested "
               + requestedRowCount
               + " rows, but this was reduced to "
               + rowCount
               + " due to the user-configured maximum sample rows limit.";
         }

         return new AIFunctionResult(AIFunctionType.INFORMATION, "Table '" + tableName + " sample data is: " + result);
      }
   }
}
