package org.dmp.service.ai.gql;

import io.cloudbeaver.server.CBApplication;
import io.cloudbeaver.server.graphql.GraphQLEndpoint;
import io.cloudbeaver.service.DBWBindingContext;
import io.cloudbeaver.service.DBWServiceInitializer;
import io.cloudbeaver.service.WebServiceBindingBase;
import org.dmp.service.ai.model.SystemMessageType;
import org.dmp.service.ai.model.inputs.DataSourceId;
import org.dmp.service.ai.model.inputs.WebAIChatConversationInput;
import org.dmp.service.ai.model.inputs.WebAIToolboxSettingsInput;
import org.dmp.service.ai.model.inputs.WebAiChatCompletionSettingsInput;
import io.cloudbeaver.service.sql.WebServiceBindingSQL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.registry.AISettingsManager;
import org.jkiss.dbeaver.model.data.json.JSONUtils;
import org.jkiss.dbeaver.model.preferences.DBPPreferenceStore;
import org.jkiss.dbeaver.runtime.DBWorkbench;
import org.jkiss.dbeaver.utils.PrefUtils;

public class WebServiceBindingAI extends WebServiceBindingBase<DBWServiceAI> implements DBWServiceInitializer {
   private static final Log log = Log.getLog(WebServiceBindingAI.class);

   public WebServiceBindingAI() {
      super(DBWServiceAI.class, new WebServiceAI(), "schema/service.ai.graphqls");
      DBPPreferenceStore store = DBWorkbench.getPlatform().getPreferenceStore();
      PrefUtils.setDefaultPreferenceValue(store, "ai.completion.includeSourceTextInQuery", true);
   }

   public void bindWiring(DBWBindingContext model) {
      model.getQueryType()
         .dataFetcher("aiSettings", env -> ((DBWServiceAI)this.getService(env)).getAiSettings())
         .dataFetcher("aiListEngines", env -> ((DBWServiceAI)this.getService(env)).getEngineConfigurations())
         .dataFetcher(
            "aiListEngineProperties",
            env -> ((DBWServiceAI)this.getService(env))
                  .getEngineConfigurationParameters(
                     getWebSession(env), (String)getArgumentVal(env, "engineId"), (Map<String, Object>)env.getArgument("settings")
                  )
         )
         .dataFetcher("aiListFunctions", env -> ((DBWServiceAI)this.getService(env)).getFunctions(getWebSession(env)))
         .dataFetcher(
            "aiListChatConversations",
            env -> ((DBWServiceAI)this.getService(env))
                  .getChatConversations(
                     getWebSession(env), (DataSourceId)JSONUtils.deserializeObject((Map)getArgument(env, "dataSourceId"), DataSourceId.class)
                  )
         )
         .dataFetcher(
            "aiChatConversationInfo",
            env -> ((DBWServiceAI)this.getService(env))
                  .getChatConversationInfo(getWebSession(env), (String)getArgumentVal(env, "conversationId"), (Boolean)env.getArgument("loadMetrics"))
         )
         .dataFetcher(
            "aiDataSourceSettings",
            env -> ((DBWServiceAI)this.getService(env))
                  .getDataSourceAiSettings(
                     GraphQLEndpoint.getServletRequestOrThrow(env),
                     getWebSession(env),
                     (DataSourceId)JSONUtils.deserializeObject((Map)getArgumentVal(env, "dataSourceId"), DataSourceId.class)
                  )
         )
         .dataFetcher("aiToolsSettings", env -> ((DBWServiceAI)this.getService(env)).getToolsSettings(getWebSession(env)));
      model.getMutationType()
         .dataFetcher(
            "aiSaveSettings",
            env -> ((DBWServiceAI)this.getService(env))
                  .saveAiSettings(getWebSession(env), new WebAISettingsConfig((Map<String, Object>)getArgumentVal(env, "settings")))
         )
         .dataFetcher(
            "aiSaveDataSourceSettings",
            env -> {
               DataSourceId dataSourceId = (DataSourceId)JSONUtils.deserializeObject((Map)getArgumentVal(env, "dataSourceId"), DataSourceId.class);
               return ((DBWServiceAI)this.getService(env))
                  .saveDataSourceAiSettings(
                     GraphQLEndpoint.getServletRequestOrThrow(env),
                     getWebSession(env),
                     dataSourceId.projectId(),
                     dataSourceId,
                     (WebAiChatCompletionSettingsInput)JSONUtils.deserializeObject((Map)getArgumentVal(env, "settings"), WebAiChatCompletionSettingsInput.class)
                  );
            }
         )
         .dataFetcher(
            "aiSaveEngineConfiguration",
            env -> ((DBWServiceAI)this.getService(env))
                  .saveEngineConfiguration(getWebSession(env), (String)getArgumentVal(env, "engineId"), (Map<String, Object>)getArgumentVal(env, "settings"))
         )
         .dataFetcher(
            "asyncAiPerformQueryCompletion",
            env -> ((DBWServiceAI)this.getService(env))
                  .performQueryCompletion(getWebSession(env), WebServiceBindingSQL.getSQLContext(env), (String)getArgumentVal(env, "request"))
         )
         .dataFetcher(
            "asyncAiPerformQueryCompletionResult",
            env -> ((DBWServiceAI)this.getService(env)).performQueryCompletionResult(getWebSession(env), (String)getArgumentVal(env, "taskId"))
         )
         .dataFetcher(
            "aiCreateChatConversation",
            env -> ((DBWServiceAI)this.getService(env))
                  .createChat(
                     getWebSession(env),
                     (WebAIChatConversationInput)JSONUtils.deserializeObject((Map)getArgument(env, "config"), WebAIChatConversationInput.class)
                  )
         )
         .dataFetcher(
            "aiUpdateChatConversation",
            env -> ((DBWServiceAI)this.getService(env))
                  .updateChatConversation(
                     getWebSession(env),
                     (String)getArgumentVal(env, "conversationId"),
                     (WebAIChatConversationInput)JSONUtils.deserializeObject((Map)getArgument(env, "config"), WebAIChatConversationInput.class)
                  )
         )
         .dataFetcher(
            "aiDeleteChatConversation",
            env -> ((DBWServiceAI)this.getService(env)).deleteChatConversation(getWebSession(env), (String)getArgumentVal(env, "conversationId"))
         )
         .dataFetcher(
            "aiSendChatMessage",
            env -> ((DBWServiceAI)this.getService(env))
                  .asyncSendChatMessage(getWebSession(env), (String)getArgumentVal(env, "conversationId"), (String)getArgumentVal(env, "prompt"))
         )
         .dataFetcher(
            "aiSendSystemChatMessage",
            env -> ((DBWServiceAI)this.getService(env))
                  .asyncSendSystemChatMessage(
                     getWebSession(env),
                     (String)getArgumentVal(env, "conversationId"),
                     SystemMessageType.valueOf((String)getArgumentVal(env, "type")),
                     (Map<String, Object>)getArgumentVal(env, "parameters")
                  )
         )
         .dataFetcher(
            "aiClearLastChatMessages",
            env -> ((DBWServiceAI)this.getService(env))
                  .setLastChatMessage(getWebSession(env), (String)getArgumentVal(env, "conversationId"), (String)getArgumentVal(env, "messageId"))
         )
         .dataFetcher(
            "aiSaveToolboxSettings",
            env -> ((DBWServiceAI)this.getService(env))
                  .saveToolboxSettings(
                     getWebSession(env),
                     (WebAIToolboxSettingsInput)JSONUtils.deserializeObject((Map)getArgumentVal(env, "server"), WebAIToolboxSettingsInput.class)
                  )
         )
         .dataFetcher(
            "aiDeleteToolbox", env -> ((DBWServiceAI)this.getService(env)).deleteToolbox(getWebSession(env), (List<String>)getArgumentVal(env, "toolboxIds"))
         )
         .dataFetcher(
            "aiSetFunctionsEnabled", env -> ((DBWServiceAI)this.getService(env)).setFunctionsEnabled(getWebSession(env), (Boolean)env.getArgument("enabled"))
         );
   }

   public void initializeService(CBApplication<?> application) {
      AISettingsManager.getInstance().addChangedListener(x -> {
         boolean aiEnabled = !x.getSettings().isAiDisabled();
         List<String> enabledFeatures = new ArrayList<>(Arrays.asList(application.getAppConfiguration().getEnabledFeatures()));
         boolean aiFeatureEnabled = enabledFeatures.contains("ai");
         if ((!aiEnabled || !aiFeatureEnabled) && (aiEnabled || aiFeatureEnabled)) {
            if (aiEnabled) {
               enabledFeatures.add("ai");
            } else {
               enabledFeatures.remove("ai");
            }

            application.getAppConfiguration().setEnabledFeatures(enabledFeatures.toArray(String[]::new));
            if (!application.isConfigurationMode()) {
               try {
                  application.flushConfiguration();
               } catch (Exception var6) {
                  log.error("Failed to save server configuration", var6);
               }
            }
         }
      });
   }
}
