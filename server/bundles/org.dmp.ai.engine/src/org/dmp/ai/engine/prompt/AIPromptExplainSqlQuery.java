package org.dmp.ai.engine.prompt;

import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.impl.AIPromptUtils;
import org.jkiss.dbeaver.model.ai.prompt.AIPromptAbstract;
import org.jkiss.dbeaver.model.logical.DBSLogicalDataSource;

public class AIPromptExplainSqlQuery extends AIPromptAbstract {
   public static final String AI_QUERY_EXPLAIN_GENERATOR_ID = "sql-explain";

   public static AIMessage createExplainQueryMessage(String query) {
      String prompt = "Explain the following query:\n```sql\n%s\n```".formatted(query);
      return AIMessage.userAutoMessage(prompt + "\nProvide some basic overview, but without going into fine details.", prompt);
   }

   public String generatorId() {
      return "sql-explain";
   }

   protected void initializePrompt(AIDatabaseContext context) {
      DBSLogicalDataSource dataSource = context == null ? null : context.getDataSource();
      this.addInstructions(AIPromptUtils.createGeneralRulesInstructions());
      if (dataSource != null) {
         this.addContexts(AIPromptUtils.describeDataSourceInfo(dataSource)).addInstructions(AIPromptUtils.createGenerateQueryInstructions(dataSource));
      }
   }
}
