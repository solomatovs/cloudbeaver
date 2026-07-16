package org.dmp.service.ai.model;

import org.dmp.ai.engine.AIChatConversation;
import org.dmp.ai.engine.AIChatConversationSettings;
import io.cloudbeaver.model.session.WebSession;
import org.dmp.service.ai.model.inputs.DataSourceId;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;

public class WebAIChatConversation {
   private final WebSession webSession;
   private final AIChatConversation conversation;
   private final SystemMessageType systemMessageType;
   private final WebAIChatConversationMetrics metrics;

   public WebAIChatConversation(WebSession webSession, AIChatConversation conversation) {
      this.webSession = webSession;
      this.conversation = conversation;
      this.systemMessageType = SystemMessageType.fromGeneratorId(conversation.getPromptGenerator().generatorId());
      this.metrics = null;
   }

   public WebAIChatConversation(WebSession webSession, AIChatConversation conversation, WebAIChatConversationMetrics metrics) {
      this.webSession = webSession;
      this.conversation = conversation;
      this.systemMessageType = SystemMessageType.fromGeneratorId(conversation.getPromptGenerator().generatorId());
      this.metrics = metrics;
   }

   public DataSourceId getDataSourceId() {
      DBPDataSourceContainer dataSourceContainer = this.conversation.getDataSource();
      return dataSourceContainer == null ? null : new DataSourceId(dataSourceContainer.getProject().getId(), dataSourceContainer.getId());
   }

   public UUID getId() {
      return this.conversation.getId();
   }

   public String getCaption() {
      return this.conversation.getCaption();
   }

   public WebAIChatConversationSettings getSettings() {
      AIChatConversationSettings settings = this.conversation.getCustomSettings();
      return settings == null ? null : new WebAIChatConversationSettings(this.webSession, settings, this.conversation.getDataSource());
   }

   public OffsetDateTime getTime() {
      LocalDateTime time = this.conversation.getMessages().isEmpty() ? this.conversation.getTime() : this.conversation.getLastMessageTime();
      return time.atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneOffset.UTC).toOffsetDateTime();
   }

   public List<WebAIMessage> getMessages() {
      return this.conversation.getMessages().stream().map(message -> new WebAIMessage(message, this.conversation)).toList();
   }

   public boolean isWaitingForResponse() {
      return org.dmp.service.ai.WebAIUtils.isWaitingForResponse(this.webSession, this.conversation);
   }

   public String getSystemMessageType() {
      return this.systemMessageType != null ? this.systemMessageType.name() : null;
   }

   public WebAIChatConversationMetrics getMetrics() {
      return this.metrics;
   }
}
