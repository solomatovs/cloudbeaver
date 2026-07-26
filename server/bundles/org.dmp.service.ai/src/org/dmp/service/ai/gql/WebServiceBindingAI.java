package org.dmp.service.ai.gql;

import graphql.schema.DataFetcher;
import io.cloudbeaver.server.graphql.GraphQLEndpoint;
import io.cloudbeaver.service.DBWBindingContext;
import io.cloudbeaver.service.WebServiceBindingBase;
import org.dmp.service.ai.model.SystemMessageType;
import org.dmp.service.ai.model.inputs.DataSourceId;
import org.dmp.service.ai.model.inputs.WebAIChatConversationInput;
import org.dmp.service.ai.model.inputs.WebAIToolboxSettingsInput;
import org.dmp.service.ai.model.inputs.WebAiChatCompletionSettingsInput;
import org.dmp.service.ai.usersettings.DmpAiUserContext;
import org.dmp.service.ai.usersettings.DmpAiUserFunctionSettingsStore;
import org.dmp.service.ai.usersettings.DmpAiUserSettingsHolder;
import org.dmp.service.ai.usersettings.DmpAiUserSettingsStore;
import io.cloudbeaver.service.sql.WebServiceBindingSQL;
import java.sql.Connection;
import java.util.List;
import java.util.Map;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.registry.AISettingsManager;
import org.jkiss.dbeaver.model.ai.registry.AIToolboxRegistry;
import org.jkiss.dbeaver.model.data.json.JSONUtils;
import org.jkiss.dbeaver.model.preferences.DBPPreferenceStore;
import org.jkiss.dbeaver.runtime.DBWorkbench;
import org.jkiss.dbeaver.utils.PrefUtils;

public class WebServiceBindingAI extends WebServiceBindingBase<DBWServiceAI> {
   private static final Log log = Log.getLog(WebServiceBindingAI.class);

   public WebServiceBindingAI() {
      super(DBWServiceAI.class, new WebServiceAI(), "schema/service.ai.graphqls");
      DBPPreferenceStore store = DBWorkbench.getPlatform().getPreferenceStore();
      PrefUtils.setDefaultPreferenceValue(store, "ai.completion.includeSourceTextInQuery", true);
      // Per-user AI settings: every AISettingsManager.getSettings() call anywhere in the
      // server resolves settings of the user bound to the current thread.
      AISettingsManager.setSettingsHolderProvider(() -> DmpAiUserSettingsHolder.INSTANCE);
      // Tools/MCP (function) settings are per-user too: the toolbox registry stops using
      // the global ai-tools.json and reads/writes the current user's AISettings instead.
      AIToolboxRegistry.setFunctionSettingsProvider(() -> DmpAiUserFunctionSettingsStore.INSTANCE);
   }

   /**
    * Wraps a data fetcher so that the whole GraphQL call runs with the session's user
    * bound to the thread (per-user AI settings resolution).
    */
   private DataFetcher<Object> withUser(DataFetcher<Object> fetcher) {
      return env -> DmpAiUserContext.withUser(getWebSession(env), () -> fetcher.get(env));
   }

   public void bindWiring(DBWBindingContext model) {
      // DDL — однократно при старте; CBDatabase к этому моменту уже инициализирован.
      try (Connection dbCon = DmpAiUserSettingsStore.openConnection()) {
         DmpAiUserSettingsStore.ensureSchema(dbCon);
      } catch (Exception e) {
         log.warn("Failed to init per-user AI settings storage: " + e.getMessage(), e);
      }

      model.getQueryType()
         .dataFetcher("aiSettings", this.withUser(env -> ((DBWServiceAI)this.getService(env)).getAiSettings()))
         .dataFetcher("aiListEngines", this.withUser(env -> ((DBWServiceAI)this.getService(env)).getEngineConfigurations()))
         .dataFetcher(
            "aiListEngineProperties",
            this.withUser(
               env -> ((DBWServiceAI)this.getService(env))
                     .getEngineConfigurationParameters(
                        getWebSession(env), (String)getArgumentVal(env, "engineId"), (Map<String, Object>)env.getArgument("settings")
                     )
            )
         )
         .dataFetcher("aiListFunctions", this.withUser(env -> ((DBWServiceAI)this.getService(env)).getFunctions(getWebSession(env))))
         .dataFetcher(
            "aiListChatConversations",
            this.withUser(
               env -> ((DBWServiceAI)this.getService(env))
                     .getChatConversations(
                        getWebSession(env), (DataSourceId)JSONUtils.deserializeObject((Map)getArgument(env, "dataSourceId"), DataSourceId.class)
                     )
            )
         )
         .dataFetcher(
            "aiChatConversationInfo",
            this.withUser(
               env -> ((DBWServiceAI)this.getService(env))
                     .getChatConversationInfo(getWebSession(env), (String)getArgumentVal(env, "conversationId"), (Boolean)env.getArgument("loadMetrics"))
            )
         )
         .dataFetcher(
            "aiDataSourceSettings",
            this.withUser(
               env -> ((DBWServiceAI)this.getService(env))
                     .getDataSourceAiSettings(
                        GraphQLEndpoint.getServletRequestOrThrow(env),
                        getWebSession(env),
                        (DataSourceId)JSONUtils.deserializeObject((Map)getArgumentVal(env, "dataSourceId"), DataSourceId.class)
                     )
            )
         )
         .dataFetcher("aiToolsSettings", this.withUser(env -> ((DBWServiceAI)this.getService(env)).getToolsSettings(getWebSession(env))));
      model.getMutationType()
         .dataFetcher(
            "aiSaveSettings",
            this.withUser(
               env -> ((DBWServiceAI)this.getService(env))
                     .saveAiSettings(getWebSession(env), new WebAISettingsConfig((Map<String, Object>)getArgumentVal(env, "settings")))
            )
         )
         .dataFetcher(
            "aiSaveDataSourceSettings",
            this.withUser(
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
         )
         .dataFetcher(
            "aiSaveEngineConfiguration",
            this.withUser(
               env -> ((DBWServiceAI)this.getService(env))
                     .saveEngineConfiguration(getWebSession(env), (String)getArgumentVal(env, "engineId"), (Map<String, Object>)getArgumentVal(env, "settings"))
            )
         )
         .dataFetcher(
            "asyncAiPerformQueryCompletion",
            this.withUser(
               env -> ((DBWServiceAI)this.getService(env))
                     .performQueryCompletion(getWebSession(env), WebServiceBindingSQL.getSQLContext(env), (String)getArgumentVal(env, "request"))
            )
         )
         .dataFetcher(
            "asyncAiPerformQueryCompletionResult",
            this.withUser(env -> ((DBWServiceAI)this.getService(env)).performQueryCompletionResult(getWebSession(env), (String)getArgumentVal(env, "taskId")))
         )
         .dataFetcher(
            "aiCreateChatConversation",
            this.withUser(
               env -> ((DBWServiceAI)this.getService(env))
                     .createChat(
                        getWebSession(env),
                        (WebAIChatConversationInput)JSONUtils.deserializeObject((Map)getArgument(env, "config"), WebAIChatConversationInput.class)
                     )
            )
         )
         .dataFetcher(
            "aiUpdateChatConversation",
            this.withUser(
               env -> ((DBWServiceAI)this.getService(env))
                     .updateChatConversation(
                        getWebSession(env),
                        (String)getArgumentVal(env, "conversationId"),
                        (WebAIChatConversationInput)JSONUtils.deserializeObject((Map)getArgument(env, "config"), WebAIChatConversationInput.class)
                     )
            )
         )
         .dataFetcher(
            "aiDeleteChatConversation",
            this.withUser(env -> ((DBWServiceAI)this.getService(env)).deleteChatConversation(getWebSession(env), (String)getArgumentVal(env, "conversationId")))
         )
         .dataFetcher(
            "aiSendChatMessage",
            this.withUser(
               env -> ((DBWServiceAI)this.getService(env))
                     .asyncSendChatMessage(getWebSession(env), (String)getArgumentVal(env, "conversationId"), (String)getArgumentVal(env, "prompt"))
            )
         )
         .dataFetcher(
            "aiSendSystemChatMessage",
            this.withUser(
               env -> ((DBWServiceAI)this.getService(env))
                     .asyncSendSystemChatMessage(
                        getWebSession(env),
                        (String)getArgumentVal(env, "conversationId"),
                        SystemMessageType.valueOf((String)getArgumentVal(env, "type")),
                        (Map<String, Object>)getArgumentVal(env, "parameters")
                     )
            )
         )
         .dataFetcher(
            "aiClearLastChatMessages",
            this.withUser(
               env -> ((DBWServiceAI)this.getService(env))
                     .setLastChatMessage(getWebSession(env), (String)getArgumentVal(env, "conversationId"), (String)getArgumentVal(env, "messageId"))
            )
         )
         .dataFetcher(
            "aiSaveToolboxSettings",
            this.withUser(
               env -> ((DBWServiceAI)this.getService(env))
                     .saveToolboxSettings(
                        getWebSession(env),
                        (WebAIToolboxSettingsInput)JSONUtils.deserializeObject((Map)getArgumentVal(env, "server"), WebAIToolboxSettingsInput.class)
                     )
            )
         )
         .dataFetcher(
            "aiDeleteToolbox",
            this.withUser(env -> ((DBWServiceAI)this.getService(env)).deleteToolbox(getWebSession(env), (List<String>)getArgumentVal(env, "toolboxIds")))
         )
         .dataFetcher(
            "aiSetFunctionsEnabled",
            this.withUser(env -> ((DBWServiceAI)this.getService(env)).setFunctionsEnabled(getWebSession(env), (Boolean)env.getArgument("enabled")))
         );
   }
}
