package org.dmp.ai.engine.prompt;

import org.dmp.ai.engine.AIConstantsPro;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.AIDatabaseScope;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.AISchemaGenerationOptions;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext.Builder;
import org.jkiss.dbeaver.model.ai.impl.AIPromptUtils;
import org.jkiss.dbeaver.model.ai.prompt.AIPromptAbstract;
import org.jkiss.dbeaver.model.exec.plan.DBCPlan;
import org.jkiss.dbeaver.model.exec.plan.DBCPlanNode;
import org.jkiss.dbeaver.model.exec.plan.DBCPlanSourceFormat;
import org.jkiss.dbeaver.model.impl.local.CachedResultSet;
import org.jkiss.dbeaver.model.logical.DBSLogicalDataSource;

public class AIPromptExplainSqlExecutionPlan extends AIPromptAbstract {
   public static final String AI_EXECUTION_PLAN_EXPLAIN_GENERATOR_ID = "sql-plan-explain";
   private static final Log log = Log.getLog(AIPromptExplainSqlExecutionPlan.class);
   private static final boolean SHOW_PLAN_QUERY = false;
   private DBCPlan plan;

   public AIPromptExplainSqlExecutionPlan() {
   }

   public AIPromptExplainSqlExecutionPlan(DBCPlan plan) {
      this.plan = plan;
   }

   public void setPlan(DBCPlan plan) {
      this.plan = plan;
   }

   public static AIMessage createExplainQueryPlanMessage(String query) {
      String prompt = "Explain SQL execution plan for the following query:\n```sql\n%s\n```".formatted(query);
      return AIMessage.userAutoMessage(
         prompt + "\nProvide execution flow information (but without too many details). Highlight hotspots. Provide hints how to improve query performance",
         prompt
      );
   }

   public String generatorId() {
      return "sql-plan-explain";
   }

   public boolean hasFeature(String feature) {
      return feature.equals("fullDDL");
   }

   public Builder configureDatabaseContext(Builder contextBuilder) {
      return contextBuilder.setScope(AIDatabaseScope.CURRENT_DATABASE)
         .setSchemaGenerationOptions(AISchemaGenerationOptions.builder().withSendFullDDL(true).build());
   }

   protected void initializePrompt(AIDatabaseContext context) {
      DBSLogicalDataSource dataSource = context == null ? null : context.getDataSource();
      this.addInstructions(AIPromptUtils.createGeneralRulesInstructions());
      if (dataSource != null) {
         this.addContexts(AIPromptUtils.describeDataSourceInfo(dataSource)).addInstructions(this.createExplainQueryPlanInstructions(dataSource));
      }

      this.addOutputFormats(AIPromptUtils.SQL_OUTPUT_FORMATS);
   }

   public String[] createExplainQueryPlanInstructions(DBSLogicalDataSource dataSource) {
      List<String> instructions = new ArrayList<>();
      instructions.add("Explain SQL execution plan for provided queries.");
      instructions.add("Provide execution flow information (but without too many details).");
      instructions.add("Highlight hotspots.");
      instructions.add("Provide hints how to improve query performance.");
      instructions.add("Do not give general advices. Return only hints related to the provided database and the execution plan.");
      instructions.add("To get information about table(s) indexes, storage information, etc use tool '" + AIConstantsPro.AI_TOOL_GET_TABLE_DETAILS + "'.");
      instructions.add("Before giving advices take into consideration DDL in the provided database snapshot.");
      instructions.add(
         "If performance is bad then do not give generic performance hints. Propose how exactly the original query can be modified to improve performance. Provide fixed queries if needed."
      );
      instructions.add("Do not ask to read table data, rely only on database schema and plan.");
      instructions.add("In case of database system tables/views you may assume their structure knowing the target database server information.");
      if (this.plan != null) {
         StringBuilder planText = new StringBuilder();
         String formatName = "plain text";
         switch (this.plan.getPlanSourceDataFormat()) {
            case NONE:
               for (DBCPlanNode node : this.plan.getPlanNodes(Map.of())) {
                  this.printPlanNodeText(node, 0, planText);
               }
               break;
            case TEXT:
            case JSON:
            case XML:
               Object rawSourceData = this.plan.getPlanSourceData();
               if (rawSourceData != null) {
                  planText.append(rawSourceData);
               }

               formatName = this.plan.getPlanSourceDataFormat().name();
               break;
            case RESULT_SET:
               Object sourceData = this.plan.getPlanSourceData();
               if (sourceData instanceof CachedResultSet crs) {
                  sourceData = List.of(crs);
               }

               if (sourceData instanceof Collection) {
                  for (Object sdi : (Collection)sourceData) {
                     if (sdi instanceof CachedResultSet crs) {
                        StringBuilder crsText = new StringBuilder();
                        this.printCachedResultSet(crs, crsText);
                     }
                  }
               }
         }

         if (this.plan.getPlanSourceDataFormat() != DBCPlanSourceFormat.RESULT_SET) {
            instructions.add("Raw execution plan in " + formatName + " format:\n" + planText);
         }
      }

      return instructions.toArray(new String[0]);
   }

   private void printCachedResultSet(CachedResultSet crs, StringBuilder text) {
      int columnCount = crs.getColumnCount();
      int[] colWidths = new int[columnCount];
      Arrays.fill(colWidths, 3);
      String[] columnNames = crs.getColumnNames();

      for (int i = 0; i < columnCount; i++) {
         String columnName = columnNames[i];
         colWidths[i] = Math.max(colWidths[i], columnName.length());
      }

      for (Object[] row : crs.getRows()) {
         for (int i = 0; i < row.length; i++) {
            Object cell = row[i];
            String str = cell == null ? "" : cell.toString();
            int cellLength = str.length();
            if (cellLength > 64) {
               cellLength = 64;
            }

            colWidths[i] = Math.max(colWidths[i], cellLength);
         }
      }

      int rowWidth = 1;

      for (int colWidth : colWidths) {
         rowWidth += colWidth + 1;
      }

      text.append('|');

      for (int i = 0; i < columnCount; i++) {
         String columnName = columnNames[i];
         text.append(columnName);
         if (columnName.length() < colWidths[i]) {
            text.append(" ".repeat(colWidths[i] - columnName.length()));
         }

         text.append("|");
      }

      text.append('\n');
      text.append("-".repeat(rowWidth));
      text.append('\n');

      for (Object[] row : crs.getRows()) {
         text.append('|');

         for (int i = 0; i < row.length; i++) {
            Object cell = row[i];
            String str = cell == null ? "" : cell.toString();
            text.append(str);
            if (str.length() < colWidths[i]) {
               text.append(" ".repeat(colWidths[i] - str.length()));
            }

            text.append('|');
         }

         text.append('\n');
      }
   }

   private void printPlanNodeText(DBCPlanNode node, int indent, StringBuilder planText) {
      planText.append("\t".repeat(indent)).append(node);
   }
}
