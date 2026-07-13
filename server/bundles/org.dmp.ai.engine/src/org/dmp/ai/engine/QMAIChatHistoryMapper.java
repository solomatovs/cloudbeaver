package org.dmp.ai.engine;

import org.dmp.ai.engine.qm.QMAIChatMessage;
import org.dmp.ai.engine.qm.QMAIChatRole;
import org.dmp.ai.engine.qm.QMAIContext;
import org.dmp.ai.engine.qm.QMAIContextObject;
import org.dmp.ai.engine.qm.QMAIContextObjectType;
import org.dmp.ai.engine.qm.QMAIConversationHistory;
import org.dmp.ai.engine.qm.QMAIDataSource;
import org.dmp.ai.engine.qm.QMAIMessageMeta;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.DBPEvaluationContext;
import org.jkiss.dbeaver.model.DBUtils;
import org.jkiss.dbeaver.model.ai.AIContextSettings;
import org.jkiss.dbeaver.model.ai.AIFunctionCall;
import org.jkiss.dbeaver.model.ai.AIFunctionCallConfirmation;
import org.jkiss.dbeaver.model.ai.AIFunctionDescriptor;
import org.jkiss.dbeaver.model.ai.AIFunctionResult;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.AIMessageMeta;
import org.jkiss.dbeaver.model.ai.AIMessageType;
import org.jkiss.dbeaver.model.ai.AIPromptGenerator;
import org.jkiss.dbeaver.model.ai.AIUsage;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.ai.prompt.AIPromptGenerateSql;
import org.jkiss.dbeaver.model.ai.registry.AIPromptGeneratorDescriptor;
import org.jkiss.dbeaver.model.ai.registry.AIPromptGeneratorRegistry;
import org.jkiss.dbeaver.model.data.json.JSONUtils;
import org.jkiss.dbeaver.model.logical.DBSLogicalDataSource;
import org.jkiss.dbeaver.model.struct.DBSObject;
import org.jkiss.dbeaver.model.struct.DBSObjectContainer;
import org.jkiss.utils.CommonUtils;

public class QMAIChatHistoryMapper {
   private static final Log log = Log.getLog(QMAIChatHistoryMapper.class);

   public static QMAIConversationHistory toQMAIChatHistory(AIChatConversation conversation, AIContextSettings contextSettings, AIDatabaseContext context) {
      List<QMAIChatMessage> chatMessages = toQMAIChatMessages(conversation.getMessages());
      DBPDataSourceContainer chatDataSource = conversation.getDataSource();
      QMAIDataSource dataSource = chatDataSource == null ? null : new QMAIDataSource(chatDataSource.getProject().getId(), chatDataSource.getId());
      String contextJson = contextSettings == null ? null : contextSettings.saveSettingsToString();
      QMAIContext qmaiContext = new QMAIContext(contextJson, context == null ? Set.of() : toQMAIContextObjects(context));
      return new QMAIConversationHistory(
         conversation.getId().toString(),
         conversation.getCaption(),
         conversation.getPromptGenerator().generatorId(),
         dataSource,
         chatMessages,
         qmaiContext,
         conversation.getNextMessageId(),
         false
      );
   }

   public static AIChatConversation toAIChatConversation(AIAssistantPro assistant, QMAIConversationHistory history, DBPDataSourceContainer container) {
      AIPromptGenerator generator = null;
      String promptGeneratorId = history.getPromptGeneratorId();
      if (promptGeneratorId != null) {
         AIPromptGeneratorDescriptor generatorDescriptor = AIPromptGeneratorRegistry.getInstance().getPromptGenerator(promptGeneratorId);
         if (generatorDescriptor != null) {
            try {
               generator = generatorDescriptor.createGenerator();
            } catch (DBException var7) {
               log.error(var7);
            }
         }
      }

      if (generator == null) {
         log.trace("AI prompt generator '" + promptGeneratorId + "' not found. Use default");
         generator = new AIPromptGenerateSql();
      }

      return new AIChatConversation(
         UUID.fromString(history.getId()),
         history.getCaption(),
         generator,
         toAIMessages(assistant, history.getMessages()),
         container,
         history.getNextMessageId()
      );
   }

   public static List<QMAIChatMessage> toQMAIChatMessages(List<AIChatMessage> messages) {
      return messages.stream()
         .filter(it -> toQMAIChatRole(it.message().getRole()) != null)
         .map(
            it -> {
               String content = it.message().getContent();
               return new QMAIChatMessage(
                  it.id(),
                  content,
                  it.message().getRawDisplayMessage(),
                  Objects.requireNonNull(toQMAIChatRole(it.message().getRole()), "Chat role is null"),
                  getFunctionCallsString(it.message()),
                  toJsonString(it.message().getFunctionResult()),
                  it.message().getTime().toInstant(ZoneOffset.UTC),
                  false,
                  toQMAIMessageMeta(it.message().getMeta())
               );
            }
         )
         .toList();
   }

   private static String getFunctionCallsString(AIMessage message) {
      return message.getConfirmation() instanceof AIFunctionCallConfirmation fcc ? toJsonString(fcc) : toJsonString(message.getFunctionCall());
   }

   private static String toJsonString(Object object) {
      return object == null ? null : JSONUtils.GSON.toJson(object);
   }

   private static QMAIChatRole toQMAIChatRole(AIMessageType role) {
      return switch (role) {
         case ASSISTANT -> QMAIChatRole.ASSISTANT;
         case CONFIRMATION -> QMAIChatRole.CONFIRMATION;
         case FUNCTION -> QMAIChatRole.FUNCTION;
         case WARNING -> QMAIChatRole.WARNING;
         case ERROR -> QMAIChatRole.ERROR;
         case USER -> QMAIChatRole.USER;
         default -> null;
      };
   }

   public static List<AIChatMessage> toAIMessages(AIAssistantPro assistant, List<QMAIChatMessage> messages) {
      return messages.stream().map(it -> {
         AIMessageType role = (AIMessageType)CommonUtils.valueOf(AIMessageType.class, it.role().name(), AIMessageType.USER);
         String content = it.content();
         String fcString = it.functionCall();
         String frString = it.functionResult();
         List<AIMessageMeta> messageMetas = toAIMessageMeta(it.meta());
         LocalDateTime messageTime = LocalDateTime.ofInstant(it.timestamp(), ZoneId.systemDefault());
         AIMessage aiMessage;
         if (!CommonUtils.isEmpty(fcString)) {
            if (role == AIMessageType.CONFIRMATION) {
               AIFunctionCallConfirmation fcc = (AIFunctionCallConfirmation)JSONUtils.GSON.fromJson(fcString, AIFunctionCallConfirmation.class);

               for (AIFunctionCall fc : fcc.getFunctionCalls()) {
                  setFunctionToFunctionCall(assistant, fc);
               }

               aiMessage = new AIMessage(fcc, messageTime);
            } else {
               AIFunctionCall fc = (AIFunctionCall)JSONUtils.GSON.fromJson(fcString, AIFunctionCall.class);
               setFunctionToFunctionCall(assistant, fc);
               AIFunctionResult fr = (AIFunctionResult)JSONUtils.GSON.fromJson(frString, AIFunctionResult.class);
               aiMessage = new AIMessage(fc, fr, messageTime, messageMetas);
            }
         } else {
            aiMessage = new AIMessage(role, content, it.displayMessage(), messageTime, messageMetas);
         }

         return new AIChatMessage(it.id(), aiMessage);
      }).toList();
   }

   private static void setFunctionToFunctionCall(AIAssistantPro assistant, AIFunctionCall fc) {
      AIFunctionDescriptor function = assistant.getToolboxManager().getFunctionByFullId(fc.getFunctionName());
      if (function != null) {
         fc.setFunction(function);
      }
   }

   public static Set<QMAIContextObject> toQMAIContextObjects(AIDatabaseContext context) {
      switch (context.getScope()) {
         case CURRENT_DATASOURCE:
            return Set.of(new QMAIContextObject(context.getDataSource().getName(), QMAIContextObjectType.DATASOURCE));
         case CURRENT_DATABASE:
            return Set.of(new QMAIContextObject(context.getScopeObject().getName(), QMAIContextObjectType.DATABASE));
         case CURRENT_SCHEMA:
            return Set.of(new QMAIContextObject(context.getScopeObject().getName(), QMAIContextObjectType.SCHEMA));
         case CUSTOM:
            return context.getCustomEntities() == null
               ? Set.of()
               : context.getCustomEntities()
                  .stream()
                  .filter(Objects::nonNull)
                  .map(entity -> new QMAIContextObject(DBUtils.getObjectFullName(entity, DBPEvaluationContext.DDL), defineObjectType(entity)))
                  .collect(Collectors.toSet());
         default:
            throw new IllegalArgumentException("Unsupported scope: " + context.getScope());
      }
   }

   public static QMAIContextObjectType defineObjectType(DBSObject object) {
      Objects.requireNonNull(object);

      return switch (object) {
         case DBSLogicalDataSource ignored -> QMAIContextObjectType.DATASOURCE;
         case DBSObjectContainer ignoredx -> QMAIContextObjectType.SCHEMA;
         case DBPDataSource ignoredxx -> QMAIContextObjectType.DATABASE;
         default -> QMAIContextObjectType.TABLE;
      };
   }

   public static List<QMAIMessageMeta> toQMAIMessageMeta(List<AIMessageMeta> meta) {
      return meta == null ? null : meta.stream().filter(it -> it.usage() != null).map(QMAIChatHistoryMapper::toQMAIMessageMeta).toList();
   }

   public static QMAIMessageMeta toQMAIMessageMeta(AIMessageMeta meta) {
      return new QMAIMessageMeta(
         meta.type(),
         meta.engineId(),
         meta.modelId(),
         meta.systemPromptLength(),
         meta.timeSpent(),
         meta.usage().totalInputTokens(),
         meta.usage().cachedTokens(),
         meta.usage().totalOutputTokens(),
         meta.usage().reasoningTokens()
      );
   }

   public static List<AIMessageMeta> toAIMessageMeta(List<QMAIMessageMeta> meta) {
      return meta == null ? null : meta.stream().map(QMAIChatHistoryMapper::toAIMessageMeta).toList();
   }

   public static AIMessageMeta toAIMessageMeta(QMAIMessageMeta meta) {
      return new AIMessageMeta(
         meta.type(),
         meta.engineId(),
         meta.modelId(),
         new AIUsage(meta.totalInputTokens(), meta.cachedTokens(), meta.totalOutputTokens(), meta.reasoningTokens()),
         meta.timeSpent(),
         meta.systemPromptLength()
      );
   }
}
