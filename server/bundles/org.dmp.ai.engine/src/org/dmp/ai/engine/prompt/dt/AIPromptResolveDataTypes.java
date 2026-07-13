package org.dmp.ai.engine.prompt.dt;

import org.dmp.ai.engine.AIAssistantPro;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;
import java.util.List;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBUtils;
import org.jkiss.dbeaver.model.ai.AIAssistantResponse;
import org.jkiss.dbeaver.model.ai.AIDatabaseScope;
import org.jkiss.dbeaver.model.ai.AIFunctionContext;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.AITextUtils;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext.Builder;
import org.jkiss.dbeaver.model.ai.impl.AIPromptUtils;
import org.jkiss.dbeaver.model.ai.prompt.AIPromptAbstract;
import org.jkiss.dbeaver.model.ai.AIConfigurationProfile;
import org.jkiss.dbeaver.model.ai.registry.AIAssistantRegistry;
import org.jkiss.dbeaver.model.ai.registry.AISettingsManager;
import org.jkiss.dbeaver.model.app.DBPWorkspace;
import org.jkiss.dbeaver.model.exec.DBCExecutionContext;
import org.jkiss.dbeaver.model.logical.DBSLogicalDataSource;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;

public class AIPromptResolveDataTypes extends AIPromptAbstract {
   public static final Gson GSON_LENIENT = new GsonBuilder().setStrictness(Strictness.LENIENT).create();
   private static final Log log = Log.getLog(AIPromptResolveDataTypes.class);
   private ResolveTargetTypeRequest request;

   public static ResolveTargetTypeResponse resolveTargetType(DBRProgressMonitor monitor, DBPWorkspace workspace, ResolveTargetTypeRequest request) throws DBException {
      DBPDataSource dataSource = request.targetContainer().getDataSource();
      if (dataSource == null) {
         throw new DBException("Target data source is not connected");
      } else {
         DBCExecutionContext executionContext = DBUtils.getDefaultContext(request.targetContainer(), false);
         if (executionContext == null) {
            throw new DBException("No execution context for target container");
         } else {
            AIPromptResolveDataTypes prompt = new AIPromptResolveDataTypes(request);
            AIMessage userMessage = AIMessage.userMessage(
               "Provide a list of target types for the given source tables to migrate them to " + dataSource.getContainer().getDriver().getFullName() + "."
            );
            AIAssistantPro assistant = (AIAssistantPro)AIAssistantRegistry.getInstance().getAssistant(workspace);
            AIDatabaseContext dbContext = new Builder(new DBSLogicalDataSource(dataSource.getContainer()))
               .setScope(AIDatabaseScope.CURRENT_DATASOURCE)
               .setExecutionContext(executionContext)
               .build();
            AIFunctionContext functionContext = new AIFunctionContext(monitor, dbContext, prompt);
            AIConfigurationProfile profile = AISettingsManager.getStaticSettings().getDefaultConfiguration();
            AIAssistantResponse result = assistant.generateText(monitor, profile, functionContext, List.of(userMessage));
            if (!result.isText()) {
               throw new DBException("Failed to resolve data types: " + result);
            } else {
               ResolveTargetTypeResponse response = null;
               response = (ResolveTargetTypeResponse)GSON_LENIENT.fromJson(AITextUtils.extractCode(result.getText()), ResolveTargetTypeResponse.class);
               if (response == null) {
                  throw new DBException("Failed to resolve target types: empty AI engine response");
               } else {
                  return response;
               }
            }
         }
      }
   }

   public String generatorId() {
      return "resolve-types";
   }

   public AIPromptResolveDataTypes() {
   }

   public AIPromptResolveDataTypes(ResolveTargetTypeRequest request) throws DBException {
      this.request = request;
   }

   protected void initializePrompt(AIDatabaseContext context) {
      if (this.request == null) {
         log.error("Data types resolve prompt is not initialized properly");
      } else {
         this.addInstructions(AIPromptUtils.createGeneralRulesInstructions());
         StringBuilder snapshot = new StringBuilder();

         for (DTTContainer dttContainer : this.request.tablesToTransfer()) {
            try {
               snapshot.append(dttContainer.asString(true));
               snapshot.append("\n");
            } catch (DBException var6) {
               log.debug("Unexpected error when generating snapshot", var6);
            }
         }

         this.addContexts(
               new String[]{"The source container is " + this.request.sourceContainer().getSQLDialect().getDialectName(), "Source tables:\n " + snapshot}
            )
            .addOutputFormats(
               new String[]{
                  "Provide the target types in a JSON format.",
                  "The table names and column names must be in original case.",
                  "Example: " + GSON_LENIENT.toJson(ResolveTargetTypeResponse.example())
               }
            );
      }
   }
}
