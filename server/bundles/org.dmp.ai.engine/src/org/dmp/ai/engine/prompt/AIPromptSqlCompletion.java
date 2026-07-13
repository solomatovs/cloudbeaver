package org.dmp.ai.engine.prompt;

import org.dmp.ai.engine.AIAssistantPro;
import java.util.List;
import java.util.Locale;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.ai.AIAssistantResponse;
import org.jkiss.dbeaver.model.ai.AIDataSourceSettings;
import org.jkiss.dbeaver.model.ai.AIDatabaseScope;
import org.jkiss.dbeaver.model.ai.AIFunctionContext;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.AITextUtils;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext.Builder;
import org.jkiss.dbeaver.model.ai.impl.AIPromptUtils;
import org.jkiss.dbeaver.model.ai.impl.MessageChunk;
import org.jkiss.dbeaver.model.ai.impl.MessageChunk.Code;
import org.jkiss.dbeaver.model.ai.impl.MessageChunk.Text;
import org.jkiss.dbeaver.model.ai.prompt.AIPromptAbstract;
import org.jkiss.dbeaver.model.ai.AIConfigurationProfile;
import org.jkiss.dbeaver.model.ai.registry.AIAssistantRegistry;
import org.jkiss.dbeaver.model.ai.registry.AISettingsManager;
import org.jkiss.dbeaver.model.ai.utils.AIUtils;
import org.jkiss.dbeaver.model.app.DBPWorkspace;
import org.jkiss.dbeaver.model.exec.DBCExecutionContext;
import org.jkiss.dbeaver.model.logical.DBSLogicalDataSource;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.utils.CommonUtils;

public class AIPromptSqlCompletion extends AIPromptAbstract {
   private static final String[] SQL_COMPLETION_INSTRUCTIONS = new String[]{
      "Scan the input for special SQL comments and them as additional instructions.",
      "Always put generated SQL in markdown code block.",
      "Otherwise, return **only** SQL fragment that should be inserted at `{CURSOR}`.",
      "Treat `{CURSOR}` as the exact insertion point. Text on both sides of `{CURSOR}` remains unchanged.",
      "The returned fragment must produce valid SQL when inserted at `{CURSOR}` with no extra edits.",
      "Do not repeat any part of the existing query, especially text that already exists to the right of `{CURSOR}`.",
      "If nothing is missing at `{CURSOR}`, or the required continuation is already present to the right of `{CURSOR}`, emit literally nothing.",
      "Do not return a full query; supply just the fragment for insertion.",
      "If there is already SQL code around `{CURSOR}`, never return a standalone query, never restart from `SELECT`, and never generate a broad multi-line replacement.",
      "If the fragment starts with a keyword that is right before the position, omit the keyword.",
      "If the cursor is right after `WHERE`, suggest only the condition without keywords.",
      "Add `AND` or `OR` keywords if needed.",
      "If the fragment is right after the keyword `JOIN` or `FROM`, suggest table name with condition."
   };
   private static final String[] SQL_COMPLETION_OUTPUT_FORMATS = new String[]{
      "A clean, raw SQL fragment with no comments or explanations.",
      "This SQL fragment will be placed exactly at `{CURSOR}`, so it must fit perfectly without any adjustments.",
      "Add spaces, tabulation, new lines to make good formatting if needed, but do not repeat any existing text around `{CURSOR}`."
   };

   public static String readCompletionSuggestion(
      DBRProgressMonitor monitor, DBPWorkspace workspace, DBCExecutionContext executionContext, String queryText, int cursorPosition
   ) throws DBException {
      AIAssistantPro aiAssistant = (AIAssistantPro)AIAssistantRegistry.getInstance().getAssistant(workspace);
      DBPDataSourceContainer dataSourceContainer = executionContext.getDataSource().getContainer();
      AIDataSourceSettings completionSettings = new AIDataSourceSettings(dataSourceContainer);
      if (!completionSettings.isMetaTransferConfirmed()) {
         throw new DBException("AI assistant disabled for " + dataSourceContainer.getName());
      } else {
         AIUtils.updateScopeSettingsIfNeeded(completionSettings, dataSourceContainer, executionContext);
         AIDatabaseScope scope = completionSettings.getScope();
         if (scope == null) {
            throw new DBException("AI scope not determined");
         } else {
            if (scope == AIDatabaseScope.CUSTOM) {
               scope = AIDatabaseScope.CURRENT_DATABASE;
            }

            DBSLogicalDataSource logicalDataSource = new DBSLogicalDataSource(dataSourceContainer);
            AIDatabaseContext aiContext = new Builder(logicalDataSource).setExecutionContext(executionContext).setScope(scope).build();
            new AIPromptSqlCompletion();
            String rawQueryText = queryText;
            if (cursorPosition <= queryText.length()) {
               queryText = queryText.substring(0, cursorPosition) + "{CURSOR}" + queryText.substring(cursorPosition);
            }

            AIFunctionContext functionContext = new AIFunctionContext(monitor, aiContext, new AIPromptSqlCompletion());
            AIMessage message = AIMessage.userMessage("Complete the following SQL query: " + queryText);
            AIConfigurationProfile profile = AISettingsManager.getStaticSettings().getDefaultConfiguration();
            AIAssistantResponse suggestion = aiAssistant.generateText(monitor, profile, functionContext, List.of(message));
            if (!suggestion.isText()) {
               throw new DBException("AI assistant returned " + suggestion + " - it cannot be used as suggestion");
            } else {
               MessageChunk[] messageChunks = AITextUtils.processAndSplitCompletion(
                  monitor, aiContext, AIAssistantRegistry.getInstance().getDescriptor().createSqlFormatter(), suggestion.getText()
               );
               String suggestionText = "";
               String suggestionCode = "";

               for (MessageChunk chunk : messageChunks) {
                  if (chunk instanceof Code code) {
                     suggestionCode = code.text();
                  } else if (chunk instanceof Text text) {
                     suggestionText = text.text();
                  }
               }

               return sanitizeCompletionSuggestion(rawQueryText, cursorPosition, suggestionText + suggestionCode);
            }
         }
      }
   }

   public String generatorId() {
      return "sql-completion";
   }

   protected void initializePrompt(AIDatabaseContext context) {
      DBSLogicalDataSource dataSource = context == null ? null : context.getDataSource();
      this.addInstructions(AIPromptUtils.createGeneralRulesInstructions());
      if (dataSource != null) {
         this.addContexts(AIPromptUtils.describeDataSourceInfo(dataSource));
      }

      this.addInstructions(SQL_COMPLETION_INSTRUCTIONS).addOutputFormats(SQL_COMPLETION_OUTPUT_FORMATS);
   }

   static String normalizeCompletionSuggestion(String suggestion) {
      String trimmedSuggestion = suggestion.trim();
      if (trimmedSuggestion.isEmpty()) {
         return "";
      } else {
         String normalizedSuggestion = trimmedSuggestion.toLowerCase(Locale.ROOT);

         return switch (normalizedSuggestion) {
            case "\"\"", "''", "(empty string)", "empty string", "(no output)", "no output", "(nothing)", "nothing" -> "";
            default -> trimmedSuggestion;
         };
      }
   }

   static String sanitizeCompletionSuggestion(String queryText, int cursorPosition, String suggestion) {
      String normalizedSuggestion = normalizeCompletionSuggestion(suggestion);
      if (CommonUtils.isEmpty(normalizedSuggestion)) {
         return "";
      } else {
         int safeCursorPosition = Math.max(0, Math.min(cursorPosition, queryText.length()));
         String rightContext = queryText.substring(safeCursorPosition);
         String trimmedSuggestion = normalizedSuggestion.stripLeading();
         String trimmedRightContext = rightContext.stripLeading();
         return trimmedRightContext.isEmpty()
               || !startsWithIgnoreCase(trimmedSuggestion, trimmedRightContext) && !startsWithIgnoreCase(trimmedRightContext, trimmedSuggestion)
            ? normalizedSuggestion
            : "";
      }
   }

   private static boolean startsWithIgnoreCase(String text, String prefix) {
      return text.length() >= prefix.length() && text.regionMatches(true, 0, prefix, 0, prefix.length());
   }
}
