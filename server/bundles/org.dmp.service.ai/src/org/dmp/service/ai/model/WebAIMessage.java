package org.dmp.service.ai.model;

import org.dmp.ai.engine.AIChatConversation;
import org.dmp.ai.engine.AIChatMessage;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.jkiss.dbeaver.model.ai.AIConfirmation;
import org.jkiss.dbeaver.model.ai.AIFunctionCall;
import org.jkiss.dbeaver.model.ai.AIFunctionCallConfirmation;
import org.jkiss.dbeaver.model.ai.AIFunctionResult;
import org.jkiss.dbeaver.model.ai.AIMessageType;

public class WebAIMessage {
   private final AIChatMessage message;
   private final AIChatConversation conversation;

   public WebAIMessage(AIChatMessage message, AIChatConversation conversation) {
      this.message = message;
      this.conversation = conversation;
   }

   public String getConversationId() {
      return this.conversation.getId().toString();
   }

   public int getId() {
      return this.message.id();
   }

   public AIMessageType getRole() {
      return this.message.message().getRole();
   }

   public String getContent() {
      return this.message.message().getContent();
   }

   public String getDisplayMessage() {
      return this.message.message().getDisplayMessage();
   }

   public AIFunctionCall getFunctionCall() {
      return this.message.message().getFunctionCall();
   }

   public List<AIFunctionCall> getConfirmationFunctionCalls() {
      return this.message.message().getConfirmation() instanceof AIFunctionCallConfirmation fcc ? fcc.getFunctionCalls() : null;
   }

   public AIConfirmation getFunctionConfirmation() {
      return this.message.message().getConfirmation();
   }

   public AIFunctionResult getFunctionResult() {
      return this.message.message().getFunctionResult();
   }

   public OffsetDateTime getTime() {
      return this.message.message().getTime().atZone(ZoneId.systemDefault()).withZoneSameInstant(ZoneOffset.UTC).toOffsetDateTime();
   }
}
