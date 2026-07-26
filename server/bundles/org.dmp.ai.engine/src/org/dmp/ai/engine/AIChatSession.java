package org.dmp.ai.engine;

import org.dmp.ai.engine.quota.QuotaStatus;
import org.dmp.ai.engine.quota.UserTokenQuotaService;
import org.dmp.ai.engine.qm.QMAIChatStorage;
import org.dmp.ai.engine.qm.QMAIConversationHistory;
import org.dmp.ai.engine.qm.QMAIDataSource;
import org.dmp.ai.engine.qm.QMAIMessageMeta;
import java.lang.reflect.InvocationTargetException;
import java.time.Duration;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.zip.CRC32;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.ai.AIDataSourceSettings;
import org.jkiss.dbeaver.model.ai.AIConfirmation;
import org.jkiss.dbeaver.model.ai.AIContextSettings;
import org.jkiss.dbeaver.model.ai.AIDatabaseScope;
import org.jkiss.dbeaver.model.ai.AIFunctionCall;
import org.jkiss.dbeaver.model.ai.AIFunctionCallConfirmation;
import org.jkiss.dbeaver.model.ai.AIFunctionResult;
import org.jkiss.dbeaver.model.ai.AIFunctionType;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.AIPromptGenerator;
import org.jkiss.dbeaver.model.ai.AITextUtils;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext.Builder;
import org.jkiss.dbeaver.model.ai.registry.AIAssistantRegistry;
import org.jkiss.dbeaver.model.ai.registry.AISettingsManager;
import org.jkiss.dbeaver.model.ai.registry.AISettingsUserContext;
import org.jkiss.dbeaver.model.ai.utils.AIUtils;
import org.jkiss.dbeaver.model.app.DBPProject;
import org.jkiss.dbeaver.model.app.DBPWorkspace;
import org.jkiss.dbeaver.model.exec.DBCExecutionContext;
import org.jkiss.dbeaver.model.logical.DBSLogicalDataSource;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.utils.RuntimeUtils;
import org.jkiss.utils.ArrayUtils;
import org.jkiss.utils.LazyValue;

public class AIChatSession {
   private static final Log log = Log.getLog(AIChatSession.class);
   private static final String DECLINED_FUNCTION_CALL_MESSAGE = "The user declined this tool call.";
   private static final DateTimeFormatter USER_DATE_TIME_FORMATTER = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM).withZone(ZoneId.systemDefault());
   private final Map<UUID, Long> conversationToContextChecksum = new WeakHashMap<>();
   private final List<AIChatListener> listeners = new ArrayList<>();
   private final DBPWorkspace workspace;
   private final AIChatContextProvider contextProvider;
   private final LazyValue<QMAIChatStorage, DBException> storage;
   private final AIChatSession.SessionIdProvider sessionIdProvider;
   private final UserTokenQuotaService quotaService;
   private final AIChatListener mainListener;
   private Map<UUID, AIChatConversation> conversations;
   private boolean busy;
   private AIAssistantPro assistant;
   private volatile boolean initialized = false;
   private volatile boolean isClosed = false;

   public AIChatSession(
      DBPWorkspace workspace,
      AIChatContextProvider contextProvider,
      LazyValue<QMAIChatStorage, DBException> storage,
      AIChatSession.SessionIdProvider sessionIdProvider,
      UserTokenQuotaService quotaService
   ) {
      this.workspace = workspace;
      this.contextProvider = contextProvider;
      this.storage = storage;
      this.sessionIdProvider = sessionIdProvider;
      this.quotaService = quotaService;
      this.addListener(quotaService);
      this.mainListener = new AIChatSession.ChatSessionListener(storage);
      this.addListener(this.mainListener);
   }

   public boolean isClosed() {
      return this.isClosed;
   }

   public void closeSession() {
      this.isClosed = true;
   }

   private void saveConversation(DBRProgressMonitor monitor, AIChatConversation conversation) throws DBException {
      if (!conversation.isTemporary()) {
         AIContextSettings contextSettings = this.getConversationSettings(conversation);
         AIDatabaseContext databaseContext = null;

         try {
            if (contextSettings != null) {
               databaseContext = this.createDatabaseContext(monitor, conversation.getPromptGenerator(), contextSettings);
            }
         } catch (DBException var6) {
            log.warn("Error creating database context for conversation save", var6);
         }

         ((QMAIChatStorage)this.storage.getInstance())
            .saveConversation(
               this.sessionIdProvider.getSessionId(monitor), QMAIChatHistoryMapper.toQMAIChatHistory(conversation, contextSettings, databaseContext)
            );
      }
   }

   public AIDatabaseContext createDatabaseContext(DBRProgressMonitor monitor, AIChatConversation conversation) throws DBException {
      AIContextSettings contextSettings = this.getConversationSettings(conversation);
      AIDatabaseContext databaseContext = null;
      if (contextSettings != null) {
         databaseContext = this.createDatabaseContext(monitor, conversation.getPromptGenerator(), contextSettings);
      }

      return databaseContext;
   }

   public AIContextSettings getConversationSettings(AIChatConversation conversation) {
      DBPDataSourceContainer dataSource = conversation.getDataSource();
      if (dataSource == null) {
         return null;
      } else {
         AIDataSourceSettings dataSourceSettings = new AIDataSourceSettings(dataSource);
         AIChatConversationSettings customSettings = conversation.getCustomSettings();
         return (AIContextSettings)(customSettings != null && !dataSourceSettings.equalsSettings(customSettings) ? customSettings : dataSourceSettings);
      }
   }

   public void init() throws DBException {
      if (!this.initialized) {
         RuntimeUtils.runTask(
            monitor -> {
               try {
                  this.conversations = new LinkedHashMap<>();

                  for (QMAIConversationHistory history : ((QMAIChatStorage)this.storage.getInstance())
                     .findConversations(this.sessionIdProvider.getSessionId(monitor))) {
                     DBPDataSourceContainer dataSourceContainer = this.getContainer(history.getDataSource());
                     AIChatConversation conversation = QMAIChatHistoryMapper.toAIChatConversation(this.getAssistant(), history, dataSourceContainer);
                     String contextJson = history.getContext().getContextJson();
                     if (contextJson != null) {
                        AIChatConversationSettings convSettings = new AIChatConversationSettings(this, conversation);
                        convSettings.loadSettingsFromString(contextJson);
                        convSettings.loadDataSourceDefaults();
                        conversation.setCustomSettings(convSettings);
                     }

                     this.conversations.put(conversation.getId(), conversation);
                  }

                  this.initialized = true;
               } catch (Exception var9) {
                  throw new InvocationTargetException(var9);
               }
            },
            "Initialize AI chat session",
            10000L
         );
      }
   }

   public AIChatConversation getLastConversation(DBPDataSourceContainer container) throws DBException {
      this.init();
      AIChatConversation lastConversation = null;

      for (AIChatConversation conversation : this.conversations.values()) {
         if (conversation.getDataSource() == container
            && (lastConversation == null || conversation.getLastMessageTime().isAfter(lastConversation.getLastMessageTime()))) {
            lastConversation = conversation;
         }
      }

      return lastConversation;
   }

   public void addConversation(AIChatConversation conversation) throws DBException {
      this.init();
      this.conversations.put(conversation.getId(), conversation);
   }

   public void removeConversation(AIChatConversation conversation) throws DBException {
      this.init();
      this.conversations.remove(conversation.getId());
      conversation.clearPendingDeclinedFunctionCallMessages();
      if (!conversation.isTemporary()) {
         ((QMAIChatStorage)this.storage.getInstance()).deleteConversation(conversation.getId().toString());
      }
   }

   public AIChatConversation getConversation(String id) throws DBException {
      return this.getConversation(UUID.fromString(id));
   }

   public AIChatConversation getConversation(UUID id) throws DBException {
      this.init();
      return this.conversations.get(id);
   }

   public List<AIChatConversation> getAllConversations(DBPDataSourceContainer container) throws DBException {
      this.init();
      return this.conversations
         .values()
         .stream()
         .filter(it -> it.getDataSource() == container)
         .sorted(Comparator.comparing(AIChatConversation::getLastMessageTime).reversed())
         .toList();
   }

   /**
    * Returns all conversations of this session regardless of their data source.
    * Used by the web listing endpoint: a {@code null} dataSourceId filter means "everything",
    * while {@link #getAllConversations(DBPDataSourceContainer)} with {@code null} would return
    * only conversations created without a data source.
    */
   public List<AIChatConversation> getAllConversations() throws DBException {
      this.init();
      return this.conversations
         .values()
         .stream()
         .sorted(Comparator.comparing(AIChatConversation::getLastMessageTime).reversed())
         .toList();
   }

   public Set<DBPDataSourceContainer> getAllDataSources() throws DBException {
      this.init();
      Set<DBPDataSourceContainer> dsList = new LinkedHashSet<>();

      for (AIChatConversation conversation : this.conversations.values()) {
         if (conversation.getDataSource() != null) {
            dsList.add(conversation.getDataSource());
         }
      }

      return dsList;
   }

   public void addListener(AIChatListener listener) {
      this.listeners.add(listener);
   }

   public void removeListener(AIChatListener listener) {
      this.listeners.remove(listener);
   }

   public <T> void notifyListeners(BiConsumer<AIChatListener, T> consumer, T payload) {
      for (AIChatListener listener : this.listeners.toArray(AIChatListener[]::new)) {
         try {
            consumer.accept(listener, payload);
         } catch (Exception var8) {
            log.error(var8);
         }
      }
   }

   public void notifyMessageChunkReceived(AIChatConversation conversation, AIChatMessage message, String chunk) {
      this.notifyListeners((listener, payload) -> listener.messageChunkReceived(conversation, message, payload), chunk);
   }

   public void notifyMessageAdd(AIChatConversation conversation, AIChatMessage message) {
      this.notifyListeners((aiChatListener, message1) -> aiChatListener.messageAdded(conversation, message1), message);
   }

   public void notifyMessageRemove(AIChatConversation conversation, AIChatMessage message) {
      int index = conversation.getMessages().indexOf(message);
      if (index >= 0) {
         this.notifyMessagesRemove(conversation, conversation.getMessages().subList(index, index + 1));
      }

      conversation.removeMessage(message);
   }

   public void notifyConversationRenamed(AIChatConversation conversation, String newName) {
      this.notifyListeners((aiChatListener, message) -> aiChatListener.conversationRenamed(conversation, newName), newName);
   }

   public void notifyMessagesRemove(AIChatConversation conversation, AIChatMessage afterInclusive) {
      int index = conversation.getMessages().indexOf(afterInclusive);
      if (index >= 0) {
         this.notifyMessagesRemove(conversation, conversation.getMessages().subList(index, conversation.getMessages().size()));
      }
   }

   private void notifyMessagesRemove(AIChatConversation conversation, List<AIChatMessage> view) {
      for (int i = view.size(); i > 0; i--) {
         this.notifyListeners((aiChatListener, message) -> aiChatListener.messageRemoved(conversation, message), view.get(i - 1));
      }
   }

   public boolean isBusy() {
      return this.busy;
   }

   public void setBusy(boolean busy) {
      if (this.busy != busy) {
         this.busy = busy;
         this.notifyListeners(AIChatListener::busyChanged, busy);
      }
   }

   public AIAssistantPro getAssistant() {
      if (this.assistant == null) {
         this.assistant = (AIAssistantPro)AIAssistantRegistry.getInstance().getAssistant(this.workspace);
      }

      return this.assistant;
   }

   public void saveConversationSettings(DBRProgressMonitor monitor, AIChatConversation conversation) throws DBException {
      this.saveConversation(monitor, conversation);
   }

   public synchronized CompletableFuture<AIChatConversation> submitConversation(
      DBRProgressMonitor monitor, AIContextSettings settings, AIChatConversation conversation, AIConfirmation confirmation
   ) throws DBException {
      if (!AIUtils.hasValidConfiguration()) {
         throw new DBException("Invalid AI engine configuration");
      } else {
         AIChatResponseConsumer subscriber = new AIChatSessionResponseConsumer(this, conversation);
         return this.processAICompletion(monitor, conversation, subscriber, settings, confirmation);
      }
   }

   public void declineFunctionCalls(AIChatConversation conversation, List<AIFunctionCall> declinedCalls) {
      if (!declinedCalls.isEmpty()) {
         conversation.addPendingDeclinedFunctionCallMessages(createDeclinedFunctionCallMessages(declinedCalls));
      }
   }

   public CompletableFuture<AIChatConversation> processAICompletion(
      DBRProgressMonitor monitor, AIChatConversation conversation, AIChatResponseConsumer chatListener, AIContextSettings settings, AIConfirmation confirmation
   ) throws DBException {
      String sessionId = this.sessionIdProvider.getSessionId(monitor);
      org.jkiss.dbeaver.model.ai.AIConfigurationProfile activeProfile =
         AISettingsManager.getInstance().getSettings().getDefaultConfigurationOrNull();
      String engineId = activeProfile == null ? null : activeProfile.getEngineId();
      QuotaStatus quotaStatus = this.quotaService.getUserQuotaStatus(sessionId, engineId);
      if (quotaStatus.exceeded()) {
         throw new DBException(
            "Token quota for " + engineId + " exceeded. The quota will be reset at " + USER_DATE_TIME_FORMATTER.format(quotaStatus.resetAt())
         );
      } else {
         AIPromptGenerator promptGenerator = conversation.getPromptGenerator();

         AIDatabaseContext context;
         try {
            context = settings == null ? null : this.createDatabaseContext(monitor, promptGenerator, settings);
         } catch (DBException var15) {
            chatListener.warning("Failed to connect to the database");
            return finishConversationWithError(conversation, chatListener, var15);
         }

         if (this.isContextChanged(conversation.getId(), context) && !conversation.isTemporary()) {
            ((QMAIChatStorage)this.storage.getInstance()).saveConversation(sessionId, QMAIChatHistoryMapper.toQMAIChatHistory(conversation, settings, context));
         }

         List<AIMessage> messages = new ArrayList<>(
            conversation.getMessages().stream().map(AIChatMessage::message).filter(m -> !m.getRole().isLocal()).toList()
         );
         messages.addAll(this.getDeclinedFunctionCallMessages(conversation, confirmation));
         AIChatRequest request = new AIChatRequest(context, messages, confirmation);

         try {
            return this.getAssistant().generateTextStream(monitor, this, conversation, request, chatListener);
         } catch (DBException var14) {
            return finishConversationWithError(conversation, chatListener, var14);
         }
      }
   }

   private List<AIMessage> getDeclinedFunctionCallMessages(AIChatConversation conversation, AIConfirmation confirmation) {
      List<AIMessage> messages = conversation.getPendingDeclinedFunctionCallMessages();
      if (messages.isEmpty()) {
         return List.of();
      } else {
         if (this.shouldConsumeDeclinedFunctionCallMessages(confirmation)) {
            conversation.clearPendingDeclinedFunctionCallMessages();
         }

         return messages;
      }
   }

   private boolean shouldConsumeDeclinedFunctionCallMessages(AIConfirmation confirmation) {
      if (confirmation == null) {
         return true;
      } else {
         return confirmation instanceof AIFunctionCallConfirmation fcc ? fcc.hasInformationFunctions(this.getAssistant().getToolboxManager()) : true;
      }
   }

   private static List<AIMessage> createDeclinedFunctionCallMessages(List<AIFunctionCall> declinedCalls) {
      List<AIMessage> messages = new ArrayList<>(declinedCalls.size() + 1);
      messages.add(
         AIMessage.systemMessage(
            "The user declined the following function call(s): "
               + String.join(", ", declinedCalls.stream().map(AIFunctionCall::getFunctionName).toList())
               + ". Continue without requesting them again for the current user request."
         )
      );

      for (AIFunctionCall functionCall : declinedCalls) {
         messages.add(AIMessage.functionCall(functionCall, new AIFunctionResult(AIFunctionType.ACTION, "The user declined this tool call.")));
      }

      return messages;
   }

   private AIDatabaseContext createDatabaseContext(DBRProgressMonitor monitor, AIPromptGenerator promptGenerator, AIContextSettings settings) throws DBException {
      DBPDataSourceContainer container = settings.getDataSourceContainer();
      if (container == null) {
         return null;
      } else {
         if (!container.isConnected()) {
            boolean connected = container.connect(monitor, true, true);
            if (!connected || !container.isConnected()) {
               String connectionError = container.getConnectionError();
               throw new DBException(
                  "Error connecting to data source '"
                     + container.getName()
                     + "'"
                     + (connectionError != null && !connectionError.isBlank() ? ": " + connectionError : "")
               );
            }
         }

         DBCExecutionContext executionContext = this.contextProvider.getExecutionContext(container);
         DBSLogicalDataSource lDataSource = DBSLogicalDataSource.createLogicalDataSource(container, executionContext);
         this.updateScopeSettingsIfNeeded(settings, container);

         assert settings.getScope() != null;

         Builder builder = new Builder(lDataSource).setScope(settings.getScope());
         if (executionContext != null) {
            builder.setExecutionContext(executionContext);
         }

         if (settings.getScope() == AIDatabaseScope.CUSTOM) {
            DBPDataSource dataSource = container.getDataSource();
            if (dataSource != null) {
               String[] customObjectIds = settings.getCustomObjectIds();
               if (!ArrayUtils.isEmpty(customObjectIds)) {
                  Set<String> idSet = new LinkedHashSet<>();
                  Collections.addAll(idSet, customObjectIds);
                  builder.setCustomEntities(AITextUtils.loadCustomEntities(monitor, dataSource, idSet));
               }
            }
         }

         return promptGenerator.configureDatabaseContext(builder).build();
      }
   }

   private static CompletableFuture<AIChatConversation> finishConversationWithError(
      AIChatConversation conversation, AIChatResponseConsumer chatListener, Throwable error
   ) {
      try {
         chatListener.error(error);
      } finally {
         chatListener.complete(List.of(), true);
      }

      return CompletableFuture.completedFuture(conversation);
   }

   public void updateScopeSettingsIfNeeded(AIContextSettings settings, DBPDataSourceContainer container) {
      if (settings.getScope() == null && container.isConnected()) {
         DBCExecutionContext executionContext = this.contextProvider.getExecutionContext(container);
         AIUtils.updateScopeSettingsIfNeeded(settings, container, executionContext);
      }
   }

   private boolean isContextChanged(UUID conversationId, AIDatabaseContext context) {
      if (context == null) {
         return false;
      } else {
         CRC32 crc32 = new CRC32();
         crc32.update(context.getScope().name().getBytes());
         if (context.getScope() == AIDatabaseScope.CUSTOM && context.getCustomEntities() != null) {
            context.getCustomEntities().stream().filter(Objects::nonNull).map(it -> it.getName().getBytes()).forEach(crc32::update);
         }

         long checksum = crc32.getValue();
         Long prevChecksum = this.conversationToContextChecksum.put(conversationId, checksum);
         return prevChecksum == null || prevChecksum != checksum;
      }
   }

   private DBPDataSourceContainer getContainer(QMAIDataSource dataSource) {
      if (dataSource == null) {
         return null;
      } else {
         DBPProject project = this.workspace.getProjectById(dataSource.projectId());
         return project == null ? null : project.getDataSourceRegistry().getDataSource(dataSource.dataSourceId());
      }
   }

   private static boolean isStatsLoggingEnabled() {
      return (Boolean)AISettingsManager.getInstance().getSettings().getProperty("ai.logStats", false);
   }

   private void logConversationStats(UUID conversationId) throws DBException {
      List<QMAIMessageMeta> conversationHistoryMeta = ((QMAIChatStorage)this.storage.getInstance()).getConversationHistoryMeta(conversationId);
      if (!conversationHistoryMeta.isEmpty()) {
         int embeddingTokenCount = 0;
         int totalPromptLength = 0;
         int totalInputTokens = 0;
         int totalOutputTokens = 0;
         int totalCachedTokens = 0;
         Duration generatingResponseDuration = Duration.ZERO;
         Duration embeddingDuration = Duration.ZERO;

         for (QMAIMessageMeta qmaiMessageMeta : conversationHistoryMeta) {
            String var12 = qmaiMessageMeta.type();
            switch (var12) {
               case "prompt":
                  totalPromptLength += qmaiMessageMeta.systemPromptLength();
                  totalInputTokens += qmaiMessageMeta.totalInputTokens();
                  totalOutputTokens += qmaiMessageMeta.totalOutputTokens();
                  totalCachedTokens += qmaiMessageMeta.cachedTokens();
                  generatingResponseDuration = generatingResponseDuration.plus(qmaiMessageMeta.timeSpent());
                  break;
               case "embedding":
                  embeddingTokenCount += qmaiMessageMeta.totalInputTokens();
                  embeddingDuration = embeddingDuration.plus(qmaiMessageMeta.timeSpent());
            }
         }

         String template = "Conversation Total Stats:\nEmbedding tokens: %d\nEmbedding duration: %s\nTotal prompt length: %d\nTotal input tokens: %d\nTotal output tokens: %d\nTotal cached tokens: %d\nGenerating response duration: %s\n\nLast Message Stats:\n%s\n";
         log.debug(
            String.format(
               template,
               embeddingTokenCount,
               embeddingDuration,
               totalPromptLength,
               totalInputTokens,
               totalOutputTokens,
               totalCachedTokens,
               generatingResponseDuration,
               conversationHistoryMeta.getLast()
            )
         );
      }
   }

   private class ChatSessionListener implements AIChatListener {
      private final LazyValue<QMAIChatStorage, DBException> storage;

      public ChatSessionListener(LazyValue<QMAIChatStorage, DBException> storage) {
         this.storage = storage;
      }

      @Override
      public void messageAdded(AIChatConversation conversation, AIChatMessage message) {
         // DMP: runTask executes on a separate thread — re-bind the settings user so the
         // per-user ai.logStats flag resolves there (messageAdded itself is invoked from
         // user-bound threads).
         String settingsUserId = AISettingsUserContext.getCurrentUserId();
         RuntimeUtils.runTask(monitor -> AISettingsUserContext.withUser(settingsUserId, () -> {
            try {
               AIChatSession.this.saveConversation(monitor, conversation);
               if (AIChatSession.isStatsLoggingEnabled()) {
                  AIChatSession.this.logConversationStats(conversation.getId());
               }
            } catch (Exception var4) {
               AIChatSession.log.error("Error appending message to chat storage", var4);
            }
         }), "Save AI conversation", 10000L);
      }

      @Override
      public void messageRemoved(AIChatConversation conversation, AIChatMessage message) {
         if (!conversation.isTemporary()) {
            try {
               ((QMAIChatStorage)this.storage.getInstance()).deleteMessage(conversation.getId().toString(), message.id());
            } catch (DBException var4) {
               AIChatSession.log.error("Error appending message to chat storage", var4);
            }
         }
      }

      @Override
      public void conversationRenamed(AIChatConversation conversation, String newName) {
         if (!conversation.isTemporary()) {
            try {
               ((QMAIChatStorage)this.storage.getInstance()).renameConversation(conversation.getId().toString(), newName);
            } catch (DBException var4) {
               AIChatSession.log.error("Error renaming conversation", var4);
            }
         }
      }
   }

   public interface SessionIdProvider {
      String getSessionId(DBRProgressMonitor var1) throws DBException;
   }
}
