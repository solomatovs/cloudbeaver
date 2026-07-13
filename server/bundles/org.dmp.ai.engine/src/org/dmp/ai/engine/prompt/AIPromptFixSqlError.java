package org.dmp.ai.engine.prompt;

import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.impl.AIPromptUtils;
import org.jkiss.dbeaver.model.ai.prompt.AIPromptAbstract;
import org.jkiss.dbeaver.model.logical.DBSLogicalDataSource;

public class AIPromptFixSqlError extends AIPromptAbstract {
   public static final String[] SQL_FIX_INSTRUCTIONS = new String[]{
      "Help users to fix errors in SQL queries.", "Generate correct query following the main idea of original query."
   };
   public static final String AI_FIX_ERROR_GENERATOR_ID = "sql-fix";

   public static AIMessage createErrorExplainMessage(String errorMessage, String query) {
      String displayMessage = "Please explain what is wrong with the following SQL query and suggest a fix for the error:\n```sql\n%s\n```\nThe error message is:\n```\n%s\n```\n"
         .formatted(query, errorMessage);
      String message = displayMessage
         + "\nKeep the answer simple and straightforward; don't need to explain the error in details. Don't provide partial queries that can't be directly executed.";
      return AIMessage.userAutoMessage(message, displayMessage);
   }

   public String generatorId() {
      return "sql-fix";
   }

   protected void initializePrompt(AIDatabaseContext context) {
      DBSLogicalDataSource dataSource = context == null ? null : context.getDataSource();
      this.addInstructions(AIPromptUtils.createGeneralRulesInstructions()).addInstructions(SQL_FIX_INSTRUCTIONS);
      if (dataSource != null) {
         this.addContexts(AIPromptUtils.describeDataSourceInfo(dataSource)).addInstructions(AIPromptUtils.createGenerateQueryInstructions(dataSource));
      }

      this.addOutputFormats(AIPromptUtils.SQL_OUTPUT_FORMATS);
   }
}
