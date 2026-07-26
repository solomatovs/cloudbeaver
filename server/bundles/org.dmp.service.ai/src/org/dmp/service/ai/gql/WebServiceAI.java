package org.dmp.service.ai.gql;

import org.dmp.ai.engine.AIChatConversation;
import org.dmp.ai.engine.AIChatConversationSettings;
import org.dmp.ai.engine.AIChatListener;
import org.dmp.ai.engine.AIChatMessage;
import org.dmp.ai.engine.AIChatSession;
import org.dmp.ai.engine.AIExtendedUsage;
import org.dmp.ai.engine.AIUtilsPro;
import org.dmp.ai.engine.AIChatSession.SessionIdProvider;
import org.dmp.ai.engine.prompt.AIPromptExplainSqlExecutionPlan;
import org.dmp.ai.engine.prompt.AIPromptExplainSqlQuery;
import org.dmp.ai.engine.prompt.AIPromptFixSqlError;
import org.dmp.ai.engine.prompt.AIPromptObjectDescribe;
import org.dmp.ai.engine.quota.UserTokenQuotaService;
import org.dmp.ai.engine.qm.QMAIChatStorage;
import org.dmp.ai.engine.qm.QMAIChatStorageInMemory;
import io.cloudbeaver.DBWebException;
import io.cloudbeaver.WebServiceUtils;
import io.cloudbeaver.model.WebAsyncTaskInfo;
import io.cloudbeaver.model.WebConnectionInfo;
import io.cloudbeaver.model.WebPropertyInfo;
import io.cloudbeaver.model.session.WebAsyncTaskProcessor;
import io.cloudbeaver.model.session.WebSession;
import org.dmp.service.ai.WebAIUtils;
import org.dmp.service.ai.usersettings.DmpAiUserContext;
import org.dmp.service.ai.model.SystemMessageType;
import org.dmp.service.ai.model.WebAIChatConversation;
import org.dmp.service.ai.model.WebAIChatConversationMetrics;
import org.dmp.service.ai.model.WebAIDataSourceSettings;
import org.dmp.service.ai.model.WebAIMessage;
import org.dmp.service.ai.model.WebAIToolboxInfo;
import org.dmp.service.ai.model.WebAIToolsSettingsInfo;
import org.dmp.service.ai.model.events.WSAiChatMessageEvent;
import org.dmp.service.ai.model.functions.WebAIFunctionInfo;
import org.dmp.service.ai.model.inputs.DataSourceId;
import org.dmp.service.ai.model.inputs.WebAIChatConversationInput;
import org.dmp.service.ai.model.inputs.WebAIFunctionSettingsInput;
import org.dmp.service.ai.model.inputs.WebAIToolboxSettingsInput;
import org.dmp.service.ai.model.inputs.WebAiChatCompletionSettingsInput;
import io.cloudbeaver.service.sql.WebSQLContextInfo;
import io.cloudbeaver.service.sql.WebSQLProcessor;
import io.cloudbeaver.service.sql.WebServiceBindingSQL;
import io.cloudbeaver.utils.ServletAppUtils;
import io.cloudbeaver.utils.WebDataSourceUtils;
import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.InvocationTargetException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.DBUtils;
import org.jkiss.dbeaver.model.ai.AIAssistant;
import org.jkiss.dbeaver.model.ai.AIAssistantResponse;
import org.jkiss.dbeaver.model.ai.AIConfigurationProfile;
import org.jkiss.dbeaver.model.ai.AIContextSettings;
import org.jkiss.dbeaver.model.ai.AIDataSourceSettings;
import org.jkiss.dbeaver.model.ai.AIDatabaseScope;
import org.jkiss.dbeaver.model.ai.AIFunctionCall;
import org.jkiss.dbeaver.model.ai.AIFunctionCallConfirmation;
import org.jkiss.dbeaver.model.ai.AIFunctionContext;
import org.jkiss.dbeaver.model.ai.AIFunctionDescriptor;
import org.jkiss.dbeaver.model.ai.AIFunctionPurpose;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.AISettings;
import org.jkiss.dbeaver.model.ai.AITextUtils;
import org.jkiss.dbeaver.model.ai.AIToolbox;
import org.jkiss.dbeaver.model.ai.AIToolboxManager;
import org.jkiss.dbeaver.model.ai.AIFunctionSettings.ToolboxSettings;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.engine.AIEngine;
import org.jkiss.dbeaver.model.ai.engine.AIEngineProperties;
import org.jkiss.dbeaver.model.ai.engine.AIModel;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext.Builder;
import org.jkiss.dbeaver.model.ai.prompt.AIPromptGenerateSql;
import org.jkiss.dbeaver.model.ai.registry.AIAssistantRegistry;
import org.jkiss.dbeaver.model.ai.registry.AIEngineDescriptor;
import org.jkiss.dbeaver.model.ai.registry.AIEngineRegistry;
import org.jkiss.dbeaver.model.ai.registry.AIPromptGeneratorDescriptor;
import org.jkiss.dbeaver.model.ai.registry.AIPromptGeneratorRegistry;
import org.jkiss.dbeaver.model.ai.registry.AISettingsManager;
import org.jkiss.dbeaver.model.ai.registry.AISettingsUserContext;
import org.jkiss.dbeaver.model.ai.utils.AIUtils;
import org.jkiss.dbeaver.model.app.DBPProject;
import org.jkiss.dbeaver.model.data.json.JSONUtils;
import org.jkiss.dbeaver.model.exec.DBCException;
import org.jkiss.dbeaver.model.exec.plan.DBCPlan;
import org.jkiss.dbeaver.model.logical.DBSLogicalDataSource;
import org.jkiss.dbeaver.model.preferences.DBPPropertyDescriptor;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.struct.DBSObject;
import org.jkiss.dbeaver.model.struct.DBSWrapper;
import org.jkiss.dbeaver.model.websocket.event.WSWorkspaceConfigurationChangedEvent;
import org.jkiss.dbeaver.runtime.DBWorkbench;
import org.jkiss.dbeaver.runtime.properties.PropertySourceEditable;
import org.jkiss.utils.CommonUtils;
import org.jkiss.utils.LazyValue;
import org.jkiss.utils.StringUtils;

public class WebServiceAI implements DBWServiceAI {
   private static final Log log = Log.getLog(WebServiceAI.class);
   public static final String AI_CHAT_ATTR = "ai_chat";
   public static final String AI_CHAT_USER_ATTR = "ai_chat_user";
   public static final String AI_WAITING_ATTR = "ai.waiting.";
   private static final ExecutorService MCP_METADATA_EXECUTOR = Executors.newFixedThreadPool(4, new ThreadFactory() {
      private final AtomicInteger counter = new AtomicInteger();

      @Override
      public Thread newThread(Runnable runnable) {
         Thread thread = new Thread(runnable, "cb-ai-mcp-metadata-" + this.counter.incrementAndGet());
         thread.setDaemon(true);
         return thread;
      }
   });

   @Override
   public WebAISettingsConfig getAiSettings() throws DBWebException {
      this.validateAiPluginEnabled();
      AISettings settings = AISettingsManager.getInstance().getSettings();
      return new WebAISettingsConfig(activeEngineId(settings), AIUtilsPro.isRagEnabled(), getAiLanguage());
   }

   @Override
   public List<WebAIEngine> getEngineConfigurations() throws DBWebException {
      this.validateAiPluginEnabled();
      List<WebAIEngine> result = new ArrayList<>();
      AIEngineRegistry.getInstance().getCompletionEngines().forEach(engineDescriptor -> result.add(new WebAIEngine(engineDescriptor)));
      return result;
   }

   @Override
   public List<WebPropertyInfo> getEngineConfigurationParameters(WebSession webSession, String engineId, Map<String, Object> settingsInput) throws DBWebException {
      this.validateAiPluginEnabled();
      AIEngineDescriptor engineDescriptor = AIEngineRegistry.getInstance().getEngineDescriptor(engineId);
      if (engineDescriptor == null) {
         throw new DBWebException("Invalid AI engine configuration ID " + engineId);
      } else {
         AIEngineProperties engineConfiguration;
         if (settingsInput != null) {
            engineConfiguration = this.toEngineConfiguration(
               webSession.getProgressMonitor(), engineId, this.fillModelDefaults(webSession.getProgressMonitor(), engineId, engineDescriptor, settingsInput)
            );
         } else {
            try {
               AISettings aiSettings = AISettingsManager.getInstance().getSettings();
               engineConfiguration = getOrCreateProfile(aiSettings, engineId).getConfiguration();
            } catch (DBException var7) {
               throw new DBWebException("Error getting engine configuration parameters", var7);
            }
         }

         return List.of(WebServiceUtils.getObjectFilteredProperties(webSession, engineConfiguration, null));
      }
   }

   @Override
   public List<WebAIFunctionInfo> getFunctions(WebSession webSession) throws DBWebException {
      AIAssistant assistant = AIAssistantRegistry.getInstance().getAssistant(webSession.getWorkspace());
      return assistant.getToolboxManager().getAllFunctions(AIFunctionPurpose.TOOL).stream().map(WebAIFunctionInfo::new).toList();
   }

   @Override
   public WebAISettingsConfig saveAiSettings(WebSession webSession, WebAISettingsConfig config) throws DBWebException {
      this.validateAiPluginEnabled();

      String activeEngine = config.getActiveEngine();
      if (AIEngineRegistry.getInstance().getEngineDescriptor(activeEngine) == null) {
         throw new DBWebException("Invalid AI engine configuration ID " + activeEngine);
      } else {
         AISettings aiSettings = AISettingsManager.getInstance().getSettings();
         try {
            aiSettings.setDefaultConfiguration(getOrCreateProfile(aiSettings, activeEngine));
         } catch (DBException e) {
            throw new DBWebException("Error activating AI engine " + activeEngine, e);
         }
         // Per-user response language lives in the user's AI settings (not in the global
         // product configuration as before).
         if (config.getLanguage() != null) {
            aiSettings.setProperty("ai.language", CommonUtils.isEmpty(config.getLanguage()) ? null : config.getLanguage());
         }
         AISettingsManager.getInstance().saveSettings();
         this.addAISettingsChangedEvent(webSession);
         return new WebAISettingsConfig(activeEngineId(aiSettings), AIUtilsPro.isRagEnabled(), getAiLanguage());
      }
   }

   @Override
   public boolean saveEngineConfiguration(WebSession webSession, String engineId, Map<String, Object> engineSettingsInput) throws DBWebException {
      this.validateAiPluginEnabled();
      AIEngineDescriptor engineDescriptor = AIEngineRegistry.getInstance().getEngineDescriptor(engineId);
      if (engineDescriptor == null) {
         throw new DBWebException("Invalid AI engine configuration ID " + engineId);
      } else {
         AISettings settings = AISettingsManager.getInstance().getSettings();
         try {
            getOrCreateProfile(settings, engineId)
               .setConfiguration(this.toEngineConfiguration(webSession.getProgressMonitor(), engineId, engineSettingsInput));
         } catch (DBException e) {
            throw new DBWebException("Error saving AI engine configuration " + engineId, e);
         }
         AISettingsManager.getInstance().saveSettings();
         this.addAISettingsChangedEvent(webSession);
         return true;
      }
   }

   @Override
   public WebAsyncTaskInfo performQueryCompletion(final WebSession webSession, final WebSQLContextInfo contextInfo, final String request) throws DBWebException {
      this.validateAiPluginEnabled();
      WebAsyncTaskProcessor<String> runnable = new WebAsyncTaskProcessor<String>() {
         public void run(DBRProgressMonitor monitor) throws InvocationTargetException {
            monitor.beginTask("Perform query completion", 1);
            monitor.subTask("Perform query completion for " + request);

            try {
               // Async task runs on a worker thread: bind the user for per-user AI settings
               this.result = DmpAiUserContext.withUser(webSession, () -> {
                  WebSQLProcessor processor = contextInfo.getProcessor();
                  DBSLogicalDataSource lDataSource = new DBSLogicalDataSource(processor.getConnection().getDataSourceContainer(), "AI logical wrapper", null);
                  AIDatabaseContext dbContext = new Builder(lDataSource).setExecutionContext(processor.getExecutionContext()).build();
                  AIAssistant assistant = AIAssistantRegistry.getInstance().getAssistant(webSession.getWorkspace());
                  AIFunctionContext fc = new AIFunctionContext(monitor, dbContext, new AIPromptGenerateSql());
                  AIMessage userMessage = AIMessage.userMessage(request);
                  AIConfigurationProfile profile = AISettingsManager.getInstance().getSettings().getDefaultConfiguration();
                  AIAssistantResponse aiResponse = assistant.generateText(monitor, profile, fc, List.of(userMessage));
                  if (aiResponse.isText()) {
                     return AITextUtils.extractGeneratedSqlQuery(monitor, dbContext, userMessage, aiResponse.getText());
                  }
                  return "";
               });
            } catch (Exception var12) {
               throw new InvocationTargetException(var12);
            } finally {
               monitor.done();
            }
         }
      };
      return webSession.createAndRunAsyncTask("AI perform completion query", runnable);
   }

   @Override
   public String performQueryCompletionResult(WebSession webSession, String taskId) throws DBWebException {
      this.validateAiPluginEnabled();
      WebAsyncTaskInfo taskStatus = webSession.asyncTaskStatus(taskId, false);
      return CommonUtils.toString(taskStatus.getResult());
   }

   @Override
   public WebAIChatConversation createChat(WebSession webSession, WebAIChatConversationInput conversationInput) throws DBWebException {
      AIChatSession aiChatSession = this.getAiChatSession(webSession);
      DBPDataSourceContainer dataSource = this.getDataSource(webSession, conversationInput.dataSourceId());

      try {
         String promptGeneratorId = conversationInput.promptGeneratorId();
         if (promptGeneratorId == null) {
            promptGeneratorId = "sql";
         }

         AIPromptGeneratorDescriptor descriptor = AIPromptGeneratorRegistry.getInstance().getPromptGenerator(promptGeneratorId);
         if (descriptor == null) {
            throw new DBWebException("Invalid prompt generator ID " + promptGeneratorId);
         } else {
            AIChatConversation newConversation = new AIChatConversation(
               conversationInput.caption() != null ? conversationInput.caption() : "New conversation", descriptor.createGenerator(), dataSource
            );
            aiChatSession.addConversation(newConversation);
            saveCompletionSettings(webSession, aiChatSession, newConversation, conversationInput.settings());
            return new WebAIChatConversation(webSession, newConversation);
         }
      } catch (DBException var8) {
         throw new DBWebException("Error creating conversation", var8);
      }
   }

   @Override
   public WebAIChatConversation updateChatConversation(WebSession webSession, String conversationId, WebAIChatConversationInput input) throws DBWebException {
      this.validateAiPluginEnabled();
      AIChatSession aiChatSession = this.getAiChatSession(webSession);
      AIChatConversation conversation = this.getAiChatConversation(webSession, conversationId);
      String caption = input.caption();
      if (caption != null) {
         this.renameConversation(aiChatSession, conversation, caption);
      }

      saveCompletionSettings(webSession, aiChatSession, conversation, input.settings());
      return new WebAIChatConversation(webSession, conversation);
   }

   @Override
   public boolean deleteChatConversation(WebSession webSession, String conversationId) throws DBWebException {
      try {
         AIChatSession aiChatSession = this.getAiChatSession(webSession);
         AIChatConversation conversation = aiChatSession.getConversation(conversationId);
         if (conversation == null) {
            throw new DBWebException("Invalid conversation ID " + conversationId);
         } else {
            aiChatSession.removeConversation(conversation);
            return true;
         }
      } catch (DBException var5) {
         throw new DBWebException(var5.getMessage(), var5);
      }
   }

   @Override
   public List<WebAIChatConversation> getChatConversations(WebSession webSession, DataSourceId dataSourceId) throws DBWebException {
      AIChatSession session = this.getAiChatSession(webSession);

      try {
         // EE parity: a null dataSourceId filter means "all conversations".
         // AIChatSession#getAllConversations(container) with a null container would return
         // only conversations created without a data source, hiding everything else.
         List<AIChatConversation> conversations = dataSourceId == null
            ? session.getAllConversations()
            : session.getAllConversations(this.getDataSource(webSession, dataSourceId));
         return conversations.stream().map(c -> new WebAIChatConversation(webSession, c)).collect(Collectors.toList());
      } catch (DBException var6) {
         throw new DBWebException(var6.getMessage(), var6);
      }
   }

   @Override
   public WebAIChatConversation getChatConversationInfo(WebSession webSession, String conversationId, Boolean loadMetrics) throws DBWebException {
      this.validateAiPluginEnabled();
      AIChatConversation conversation = this.getAiChatConversation(webSession, conversationId);
      WebAIChatConversationMetrics metrics = null;
      if (loadMetrics != null && loadMetrics) {
         AIExtendedUsage aiExtendedUsage = conversation.computeUsage();
         metrics = WebAIChatConversationMetrics.from(aiExtendedUsage);
      }

      return new WebAIChatConversation(webSession, conversation, metrics);
   }

   @Override
   public WebServiceAI.WebAISendChatMessageInfo asyncSendChatMessage(WebSession webSession, String conversationId, String prompt) throws DBWebException {
      this.validateAiPluginEnabled();

      try {
         AIChatSession aiChatSession = this.getAiChatSession(webSession);
         AIChatConversation conversation = aiChatSession.getConversation(conversationId);
         if (conversation == null) {
            throw new DBWebException("Invalid chat conversation ID " + conversationId);
         } else if (prompt.trim().isEmpty()) {
            throw new DBWebException("Invalid prompt");
         } else {
            AIMessage message = AIMessage.userMessage(prompt.trim());
            return this.submitPrompt(webSession, aiChatSession, conversation, message);
         }
      } catch (DBException var7) {
         throw new DBWebException(var7.getMessage(), var7);
      }
   }

   private WebServiceAI.WebAISendChatMessageInfo submitPrompt(
      WebSession webSession, AIChatSession aiChatSession, AIChatConversation conversation, AIMessage message
   ) throws DBException {
      if (!this.isMetaTransferConfirmed(conversation)) {
         throw new DBWebException("AI services restricted for '%s'. Please contact your administrator if you need it.".formatted(conversation.getDataSource()));
      } else {
         String caption = conversation.getCaption();
         AIChatMessage promptMessage = conversation.addMessage(message);
         webSession.addSessionEvent(new WSAiChatMessageEvent(new WebAIMessage(promptMessage, conversation)));
         aiChatSession.notifyMessageAdd(conversation, promptMessage);
         if (!CommonUtils.equalObjects(caption, conversation.getCaption())) {
            aiChatSession.notifyConversationRenamed(conversation, conversation.getCaption());
         }

         AIChatMessage result = new AIChatMessage(conversation.getNextMessageId(), AIMessage.assistantMessage("", null));
         if (!AIUtils.hasValidConfiguration()) {
            throw new DBWebException("Invalid configuration");
         } else if (WebAIUtils.isWaitingForResponse(webSession, conversation)) {
            throw new DBWebException("Conversation is already waiting for response");
         } else {
            WebAIUtils.scheduleConversationSubmission(webSession, aiChatSession, conversation, null, "AI completion");
            return new WebServiceAI.WebAISendChatMessageInfo(
               new WebAIChatConversation(webSession, conversation), new WebAIMessage(promptMessage, conversation), new WebAIMessage(result, conversation)
            );
         }
      }
   }

   private boolean isMetaTransferConfirmed(AIChatConversation conversation) {
      DBPDataSourceContainer dataSourceContainer = conversation.getDataSource();
      if (dataSourceContainer == null) {
         return true;
      } else {
         AIDataSourceSettings dsSettings = new AIDataSourceSettings(dataSourceContainer);
         return dsSettings.isMetaTransferConfirmed();
      }
   }

   @Override
   public boolean setLastChatMessage(WebSession webSession, String conversationId, String messageId) throws DBWebException {
      AIChatSession chatSession = this.getAiChatSession(webSession);
      AIChatConversation conversation = this.getAiChatConversation(webSession, conversationId);
      AIChatMessage message = conversation.getMessages()
         .stream()
         .filter(m -> messageId.equals(CommonUtils.toString(m.id())))
         .findFirst()
         .orElseThrow(() -> new DBWebException("Invalid message ID " + messageId));
      chatSession.notifyMessagesRemove(conversation, message);
      conversation.clearMessagesAfter(message);
      return true;
   }

   @Override
   public WebServiceAI.WebAISendChatMessageInfo asyncSendSystemChatMessage(
      WebSession webSession, String conversationId, SystemMessageType messageType, Map<String, Object> parameters
   ) throws DBWebException {
      AIChatSession chatSession = this.getAiChatSession(webSession);
      AIChatConversation conversation = this.getAiChatConversation(webSession, conversationId);

      try {
         AIMessage message = switch (messageType) {
            case ERROR -> {
               String errorCaption = Optional.ofNullable(JSONUtils.getString(parameters, "errorMessage"))
                  .map(s -> "Fix error: \"" + StringUtils.truncateText(s, 30) + "\"")
                  .orElse("Fix error");
               conversation.setCaption(errorCaption);
               yield this.getErrorMessage(parameters);
            }
            case DESCRIBE -> {
               AIMessage describeObjectMessage = this.getDescribeObjectMessage(webSession, conversation, parameters);
               conversation.setCaption(describeObjectMessage.getDisplayMessage());
               yield describeObjectMessage;
            }
            case EXPLAIN_QUERY -> {
               String query = JSONUtils.getString(parameters, "query");
               if (CommonUtils.isEmpty(query)) {
                  throw new DBWebException("Query is not specified");
               }

               conversation.setCaption("Explain query: \"" + StringUtils.truncateText(query, 30) + "\"");
               yield AIPromptExplainSqlQuery.createExplainQueryMessage(query);
            }
            case EXPLAIN_EXECUTION_PLAN -> {
               String query = JSONUtils.getString(parameters, "query");
               if (CommonUtils.isEmpty(query)) {
                  throw new DBWebException("Query is not specified");
               }

               this.resolveExecutionPlan(webSession, conversation, query, parameters);
               conversation.setCaption("Explain execution plan: \"" + StringUtils.truncateText(query, 30) + "\"");
               yield AIPromptExplainSqlExecutionPlan.createExplainQueryPlanMessage(query);
            }
         };
         return this.submitPrompt(webSession, chatSession, conversation, message);
      } catch (DBException var9) {
         throw new DBWebException("Error creating system chat message", var9);
      }
   }

   private void resolveExecutionPlan(WebSession webSession, AIChatConversation conversation, String query, Map<String, Object> parameters) throws DBWebException {
      DBPDataSourceContainer dataSource = conversation.getDataSource();
      if (dataSource == null) {
         throw new DBWebException("Conversation has no data source");
      } else {
         Map<String, Object> configuration = JSONUtils.getObjectOrNull(parameters, "executionPlanConfiguration");
         if (configuration == null) {
            configuration = new HashMap<>();
         }

         WebConnectionInfo connectionInfo = WebDataSourceUtils.getWebConnectionInfo(webSession, dataSource.getProject().getId(), dataSource.getId());
         WebSQLProcessor processor = WebServiceBindingSQL.getSQLProcessor(connectionInfo);
         DBCPlan executionPlan = processor.explainExecutionPlan(webSession.getProgressMonitor(), query, configuration).getPlan();
         if (conversation.getPromptGenerator() instanceof AIPromptExplainSqlExecutionPlan generator) {
            generator.setPlan(executionPlan);
         } else {
            throw new DBWebException(
               "Invalid conversation generator: %s, expected %s".formatted(conversation.getPromptGenerator().generatorId(), "sql-plan-explain")
            );
         }
      }
   }

   @Override
   public WebAIDataSourceSettings getDataSourceAiSettings(HttpServletRequest request, WebSession webSession, DataSourceId dataSourceId) throws DBWebException {
      DBPDataSourceContainer dataSourceContainer = this.getDataSource(webSession, dataSourceId);
      AIContextSettings settings = new AIDataSourceSettings(dataSourceContainer);
      String userOrigin = ServletAppUtils.getOriginFromRequest(request);
      return new WebAIDataSourceSettings(settings, userOrigin);
   }

   @Override
   public WebAIDataSourceSettings saveDataSourceAiSettings(
      HttpServletRequest request, WebSession webSession, String projectId, DataSourceId dataSourceId, WebAiChatCompletionSettingsInput settingsInput
   ) throws DBWebException {
      DBPDataSourceContainer dataSourceContainer = this.getDataSource(webSession, dataSourceId);
      AIDataSourceSettings aiSettings = new AIDataSourceSettings(dataSourceContainer);
      if (settingsInput.mcpEnabled() != null) {
         aiSettings.setMcpEnabled(settingsInput.mcpEnabled());
      }

      if (settingsInput.metaTransferConfirmed() != null) {
         aiSettings.setMetaTransferConfirmed(settingsInput.metaTransferConfirmed());
      }

      if (settingsInput.scope() != null) {
         aiSettings.setScope(settingsInput.scope());
      }

      if (settingsInput.customObjectIds() != null) {
         aiSettings.setCustomObjectIds(WebAIUtils.convertNodePathsToObjectIds(webSession, dataSourceContainer.getProject(), settingsInput.customObjectIds()));
      }

      aiSettings.saveSettings();
      String userOrigin = ServletAppUtils.getOriginFromRequest(request);
      return new WebAIDataSourceSettings(aiSettings, userOrigin);
   }

   @Override
   public WebAIToolsSettingsInfo getToolsSettings(WebSession webSession) throws DBWebException {
      this.validateAiPluginEnabled();
      AIToolboxManager toolboxManager = this.getToolboxManager(webSession);
      List<AIToolbox> toolboxes = toolboxManager.getAllToolboxes();
      // The metadata executor threads are not user-bound: capture the current user and
      // re-bind it there so per-user tools settings resolve correctly.
      String settingsUserId = DmpAiUserContext.getCurrentUserId();
      List<WebAIToolboxInfo> servers = toolboxes.stream()
         .map(toolbox -> CompletableFuture.supplyAsync(() -> {
            WebAIToolboxInfo[] info = new WebAIToolboxInfo[1];
            AISettingsUserContext.withUser(settingsUserId, () -> info[0] = WebAIToolboxInfo.fromToolbox(toolboxManager, toolbox));
            return info[0];
         }, MCP_METADATA_EXECUTOR))
         .map(CompletableFuture::join)
         .toList();
      boolean functionsEnabled = toolboxManager.getFunctionSettings().isFunctionsEnabled();
      return new WebAIToolsSettingsInfo(servers, functionsEnabled);
   }

   @Override
   public WebAIToolsSettingsInfo setFunctionsEnabled(WebSession webSession, boolean enabled) throws DBWebException {
      this.validateAiPluginEnabled();
      AIToolboxManager toolboxManager = this.getToolboxManager(webSession);
      toolboxManager.getFunctionSettings().setFunctionsEnabled(enabled);

      try {
         toolboxManager.saveFunctionSettings();
      } catch (DBCException var5) {
         throw new DBWebException("Error saving AI function settings", var5);
      }

      return this.getToolsSettings(webSession);
   }

   @Override
   public WebAIToolboxInfo saveToolboxSettings(WebSession webSession, WebAIToolboxSettingsInput server) throws DBWebException {
      this.validateAiPluginEnabled();
      AIToolboxManager toolboxManager = this.getToolboxManager(webSession);
      if (CommonUtils.isEmpty(server.getId())) {
         throw new DBWebException("Toolbox ID is not specified");
      } else {
         // External (MCP) toolboxes are not supported in this fork; only the internal "db" toolbox is available.
         AIToolbox toolbox = toolboxManager.getToolbox(server.getId());
         if (toolbox == null) {
            throw new DBWebException("Invalid toolbox ID " + server.getId());
         } else {
            ToolboxSettings toolboxSettings = toolboxManager.getFunctionSettings().getToolboxSettings(toolbox);
            if (server.getEnabled() != null) {
               toolboxSettings.setEnabled(server.getEnabled());
            }

            if (server.getTools() != null) {
               for (WebAIFunctionSettingsInput toolInput : server.getTools()) {
                  if (toolInput.getEnabled() != null) {
                     AIFunctionDescriptor function = toolbox.getFunctionById(toolInput.getId());
                     this.setFunctionEnabled(toolboxSettings, function, toolInput.getId(), toolInput.getEnabled());
                  }
               }
            }

            try {
               toolboxManager.saveFunctionSettings();
            } catch (DBCException var9) {
               throw new DBWebException("Error saving toolbox settings", var9);
            }

            return WebAIToolboxInfo.fromToolbox(toolboxManager, toolbox);
         }
      }
   }

   @Override
   public List<WebAIToolboxInfo> deleteToolbox(WebSession webSession, List<String> toolboxIds) throws DBWebException {
      this.validateAiPluginEnabled();
      if (toolboxIds.isEmpty()) {
         throw new DBWebException("Toolbox IDs are not specified");
      } else if (toolboxIds.contains("db")) {
         throw new DBWebException("Internal toolbox cannot be deleted");
      } else {
         AIToolboxManager toolboxManager = this.getToolboxManager(webSession);
         Set<String> toolboxIdSet = new HashSet<>(toolboxIds);

         for (String toolboxId : toolboxIdSet) {
            if (toolboxManager.getToolbox(toolboxId) == null) {
               throw new DBWebException("Invalid toolbox ID " + toolboxId);
            }
         }

         List<WebAIToolboxInfo> deletedToolboxes = toolboxManager.getAllToolboxes()
            .stream()
            .filter(toolbox -> toolboxIdSet.contains(toolbox.getToolboxId()))
            .map(toolbox -> WebAIToolboxInfo.fromToolbox(toolboxManager, toolbox))
            .toList();
         List<AIToolbox> externalToolboxes = toolboxManager.getAllToolboxes()
            .stream()
            .filter(toolbox -> !"db".equals(toolbox.getToolboxId()))
            .filter(toolbox -> !toolboxIdSet.contains(toolbox.getToolboxId()))
            .toList();

         try {
            toolboxManager.saveToolboxSettings(externalToolboxes);

            for (String toolboxIdx : toolboxIdSet) {
               toolboxManager.getFunctionSettings().removeToolboxSettings(toolboxIdx);
            }

            toolboxManager.saveFunctionSettings();
            return deletedToolboxes;
         } catch (DBException var9) {
            throw new DBWebException("Error deleting MCP server configuration", var9);
         }
      }
   }

   private AIMessage getErrorMessage(Map<String, Object> parameters) throws DBException {
      String errorMessage = JSONUtils.getString(parameters, "errorMessage");
      if (CommonUtils.isEmpty(errorMessage)) {
         throw new DBWebException("Error message is not specified");
      } else {
         String query = JSONUtils.getString(parameters, "query");
         if (CommonUtils.isEmpty(query)) {
            throw new DBWebException("Provided query is empty");
         } else {
            return AIPromptFixSqlError.createErrorExplainMessage(errorMessage, query);
         }
      }
   }

   private AIMessage getDescribeObjectMessage(WebSession webSession, AIChatConversation conversation, Map<String, Object> parameters) throws DBException {
      String nodePath = JSONUtils.getString(parameters, "nodePath");
      if (CommonUtils.isEmpty(nodePath)) {
         throw new DBWebException("Node path is not specified");
      } else {
         if (webSession.getNavigatorModelOrThrow().getNodeByPath(webSession.getProgressMonitor(), nodePath) instanceof DBSWrapper wrapper
            && wrapper.getObject() != null) {
            List<DBSObject> objects = List.of(wrapper.getObject());
            AIDatabaseContext databaseContext = AIPromptObjectDescribe.createDatabaseContext(webSession.getProgressMonitor(), objects);
            AIChatConversationSettings customSettings = conversation.getCustomSettings();

            assert customSettings != null;

            customSettings.setScope(databaseContext.getScope());
            if (customSettings.getScope() == AIDatabaseScope.CUSTOM && databaseContext.getCustomEntities() != null) {
               List<String> objectIds = databaseContext.getCustomEntities().stream().<String>map(DBUtils::getObjectFullId).toList();
               customSettings.setCustomObjectIds(objectIds.toArray(new String[0]));
            }

            conversation.setCustomSettings(customSettings);
            return AIPromptObjectDescribe.createDescribeMessage(objects);
         }

         throw new DBWebException("Invalid object id " + nodePath);
      }
   }

   private AIChatSession getAiChatSession(WebSession webSession) throws DBWebException {
      this.validateAiPluginEnabled();
      String aiChatSessionUser = (String)webSession.getAttribute("ai_chat_user");
      boolean sameUser = webSession.isAuthorizedInSecurityManager() && CommonUtils.equalObjects(webSession.getUserId(), aiChatSessionUser);
      if (sameUser || webSession.getUserId() == null) {
         AIChatSession aiChatSession = (AIChatSession)webSession.getAttribute("ai_chat");
         if (aiChatSession != null) {
            return aiChatSession;
         }
      }

      return this.createChatSession(webSession);
   }

   private AIChatSession createChatSession(final WebSession webSession) {
      // This fork has no QM-backed AI chat storage (EE WebSessionPro#getQmController),
      // so chat history is kept in the process-wide in-memory storage keyed by user id.
      // The singleton (not a per-session instance) is required: AIChatSession is recreated
      // on re-login/session refresh and repopulates its conversations from this storage.
      LazyValue<QMAIChatStorage, DBException> qmChatStorage = new LazyValue<QMAIChatStorage, DBException>() {
         protected QMAIChatStorage initialize() {
            return QMAIChatStorageInMemory.getInstance();
         }
      };
      // Storage key: user id when authenticated, web session id for anonymous sessions
      // (ConcurrentHashMap in the storage does not accept null keys).
      SessionIdProvider sessionIdProvider = monitor -> {
         String userId = webSession.getUserId();
         return userId != null ? userId : webSession.getSessionId();
      };
      final AIChatSession aiChatSession = new AIChatSession(
         webSession.getWorkspace(),
         dataSourceContainer -> DBUtils.getDefaultContext(dataSourceContainer, false),
         qmChatStorage,
         sessionIdProvider,
         new UserTokenQuotaService(Clock.systemUTC(), qmChatStorage)
      );
      aiChatSession.addListener(new AIChatListener() {
         public void messageAdded(AIChatConversation conversation, AIChatMessage message) {
            if (message.message().getConfirmation() instanceof AIFunctionCallConfirmation fcc) {
               for (AIFunctionCall fc : fcc.getFunctionCalls()) {
                  AIFunctionDescriptor function = fc.getOrResolveFunction(aiChatSession.getAssistant().getToolboxManager());
                  if (function == null) {
                     WebServiceAI.log.warn("Function is not found for function call " + fc.getFunctionName());
                  }
               }

               WebAIMessage confirmationMessage = new WebAIMessage(message, conversation);
               WSAiChatMessageEvent event = new WSAiChatMessageEvent(confirmationMessage);
               webSession.addSessionEvent(event);
            }
         }
      });
      webSession.setAttribute("ai_chat", aiChatSession);
      if (webSession.getUser() != null) {
         String userId = webSession.getUserId();
         webSession.setAttribute("ai_chat_user", userId);
      }

      return aiChatSession;
   }

   private AIChatConversation getAiChatConversation(WebSession webSession, String conversationId) throws DBWebException {
      try {
         AIChatSession aiChatSession = this.getAiChatSession(webSession);
         AIChatConversation conversation = aiChatSession.getConversation(conversationId);
         if (conversation == null) {
            throw new DBWebException("Invalid chat conversation ID " + conversationId);
         } else {
            return conversation;
         }
      } catch (DBException var5) {
         throw new DBWebException(var5.getMessage(), var5);
      }
   }

   private DBPDataSourceContainer getDataSource(WebSession webSession, DataSourceId dataSourceId) throws DBWebException {
      return dataSourceId == null
         ? null
         : WebDataSourceUtils.getWebConnectionInfo(webSession, dataSourceId.projectId(), dataSourceId.connectionId()).getDataSourceContainer();
   }

   private void validateAiPluginEnabled() throws DBWebException {
      boolean isAiEnabled = ServletAppUtils.getServletApplication().getAppConfiguration().isFeatureEnabled("ai");
      if (!isAiEnabled) {
         throw new DBWebException("AI feature is disabled");
      }
   }

   private void addAISettingsChangedEvent(WebSession webSession) {
      ServletAppUtils.getServletApplication()
         .getEventController()
         .addEvent(new WSWorkspaceConfigurationChangedEvent("ai-configuration.json", webSession.getSessionId(), webSession.getUserId()));
   }

   private AIToolboxManager getToolboxManager(WebSession webSession) throws DBWebException {
      try {
         return AIAssistantRegistry.getInstance().getAssistant(webSession.getWorkspace()).getToolboxManager();
      } catch (Exception var3) {
         throw new DBWebException("Error loading AI toolbox manager", var3);
      }
   }

   private void setFunctionEnabled(ToolboxSettings toolboxSettings, AIFunctionDescriptor function, String functionId, boolean enabled) {
      if (enabled) {
         toolboxSettings.getDisabledFunctions().remove(functionId);
         if (function == null || !function.isEnabledByDefault()) {
            toolboxSettings.getEnabledFunctions().add(functionId);
         }
      } else {
         toolboxSettings.getEnabledFunctions().remove(functionId);
         if (function == null || function.isEnabledByDefault()) {
            toolboxSettings.getDisabledFunctions().add(functionId);
         }
      }
   }

   private Map<String, Object> fillModelDefaults(
      DBRProgressMonitor monitor, String engineId, AIEngineDescriptor engineDescriptor, Map<String, Object> engineSettingsInput
   ) throws DBWebException {
      AIEngineProperties configuration;
      try {
         configuration = getOrCreateProfile(AISettingsManager.getInstance().getSettings(), engineId).getConfiguration();
      } catch (DBException var11) {
         throw new DBWebException("Error converting engine configuration", var11);
      }

      Map<String, Object> inputProperties = JSONUtils.getObject(engineSettingsInput, "properties");
      if (!configuration.isValidConfiguration()) {
         inputProperties.put("contextWindowSize", 16384);
         return engineSettingsInput;
      } else if (!engineDescriptor.isProvidesMetadata()) {
         return engineSettingsInput;
      } else {
         try {
            AIEngine<?> engine = engineDescriptor.createEngineInstance(configuration);

            try {
               Object modelId = inputProperties.get("model");
               AIModel model = engine.getModels(monitor).stream().filter(m -> Objects.equals(m.name(), modelId)).findFirst().orElse(null);
               if (model != null) {
                  inputProperties.put("contextWindowSize", model.contextWindowSize());
                  inputProperties.put("temperature", model.defaultTemperature());
               } else {
                  inputProperties.put("contextWindowSize", 16384);
                  log.info("Model " + modelId + " not found");
               }
            } catch (Throwable var12) {
               if (engine != null) {
                  try {
                     engine.close();
                  } catch (Throwable var10) {
                     var12.addSuppressed(var10);
                  }
               }

               throw var12;
            }

            if (engine != null) {
               engine.close();
            }
         } catch (DBException var13) {
            log.info("Error fetching models ", var13);
         }

         return engineSettingsInput;
      }
   }

   private AIEngineProperties toEngineConfiguration(DBRProgressMonitor progressMonitor, String engineId, Map<String, Object> engineSettingsInput) throws DBWebException {
      Map<String, Object> engineProperties = JSONUtils.getObject(engineSettingsInput, "properties");
      if (engineProperties.get("temperature") instanceof String stringValue && stringValue.isBlank()) {
         engineProperties.put("temperature", 0.0);
      }

      if (engineProperties.get("contextWindowSize") instanceof String stringValue && stringValue.isBlank()) {
         engineProperties.put("contextWindowSize", 16384);
      }

      try {
         AIEngineProperties configuration = getOrCreateProfile(AISettingsManager.getInstance().getSettings(), engineId).getConfiguration();
         PropertySourceEditable pse = new PropertySourceEditable(configuration, configuration);
         pse.collectProperties();

         for (DBPPropertyDescriptor pd : pse.getProperties()) {
            Object value = engineProperties.get(pd.getId());
            if (value != null) {
               pse.setPropertyValue(progressMonitor, pd.getId(), value);
            }
         }

         return configuration;
      } catch (DBException var12) {
         throw new DBWebException("Error converting engine configuration", var12);
      }
   }

   private void renameConversation(AIChatSession chatSession, AIChatConversation conversation, String newName) {
      conversation.setCaption(newName.trim());
      chatSession.notifyConversationRenamed(conversation, newName.trim());
   }

   private static void saveCompletionSettings(
      WebSession webSession, AIChatSession session, AIChatConversation conversation, WebAiChatCompletionSettingsInput settingsInput
   ) throws DBWebException {
      AIChatConversationSettings settings = WebAIUtils.getConversationSettings(session, conversation);
      if (settings != null && settingsInput != null) {
         if (settingsInput.metaTransferConfirmed() != null) {
            settings.setMetaTransferConfirmed(settingsInput.metaTransferConfirmed());
         }

         if (settingsInput.scope() != null) {
            settings.setScope(settingsInput.scope());
         }

         if (settingsInput.customObjectIds() != null) {
            DBPProject project = conversation.getDataSource() == null ? null : conversation.getDataSource().getProject();
            if (project != null) {
               settings.setCustomObjectIds(WebAIUtils.convertNodePathsToObjectIds(webSession, project, settingsInput.customObjectIds()));
            }
         }

         try {
            settings.saveSettings();
         } catch (DBException var6) {
            throw new DBWebException("Error saving AI completion settings", var6);
         }
      }
   }

   private static String getAiLanguage() {
      String language = AISettingsManager.getInstance().getSettings().getProperty("ai.language");
      if (CommonUtils.isEmpty(language)) {
         language = DBWorkbench.getPlatform().getPreferenceStore().getString("ai.language");
      }
      return language;
   }

   private static String activeEngineId(AISettings settings) {
      AIConfigurationProfile profile = settings.getDefaultConfigurationOrNull();
      return profile == null ? null : profile.getEngineId();
   }

   private static AIConfigurationProfile getOrCreateProfile(AISettings settings, String engineId) throws DBException {
      // The current AI base keys configuration profiles by id; the legacy per-engine
      // configuration maps to a profile whose id equals the engine id.
      AIConfigurationProfile profile = settings.getConfigurationOrNull(engineId);
      if (profile == null) {
         AIEngineDescriptor descriptor = AIEngineRegistry.getInstance().getEngineDescriptor(engineId);
         if (descriptor == null) {
            throw new DBException("Invalid AI engine configuration ID " + engineId);
         }

         profile = settings.createConfiguration(engineId, descriptor);
      }

      return profile;
   }

   public static record WebAISendChatMessageInfo(WebAIChatConversation conversation, WebAIMessage userMessage, WebAIMessage assistantMessage) {
   }
}
