package org.dmp.service.ai.model.events;

import org.dmp.service.ai.model.WebAIMessage;
import java.time.format.DateTimeFormatter;
import org.jkiss.dbeaver.model.ai.AIFunctionCall;
import org.jkiss.dbeaver.model.ai.AIFunctionCallConfirmation;
import org.jkiss.dbeaver.model.ai.AIFunctionResult;
import org.jkiss.dbeaver.model.websocket.event.session.WSAbstractSessionEvent;
import org.jkiss.utils.CommonUtils;

public class WSAiChatMessageEvent extends WSAbstractSessionEvent {
   private static final String ID = "cb_ai_chat_message";
   private final String messageId;
   private final String conversationId;
   private final String content;
   private final String displayMessage;
   private final String role;
   private final String time;
   private AIFunctionCallConfirmation functionConfirmation;
   private final AIFunctionCall functionCall;
   private final AIFunctionResult functionResult;

   public WSAiChatMessageEvent(WebAIMessage message) {
      super("cb_ai_chat_message", "cb_ai");
      this.messageId = CommonUtils.toString(message.getId());
      this.conversationId = message.getConversationId();
      this.displayMessage = message.getDisplayMessage();
      this.content = message.getContent();
      this.role = message.getRole().name();
      this.time = message.getTime().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
      this.functionCall = message.getFunctionCall();
      this.functionResult = message.getFunctionResult();
      if (message.getConfirmationFunctionCalls() != null) {
         this.functionConfirmation = new AIFunctionCallConfirmation(message.getConfirmationFunctionCalls());
      }
   }

   public String getConversationId() {
      return this.conversationId;
   }

   public String getMessageId() {
      return this.messageId;
   }

   public String getDisplayMessage() {
      return this.displayMessage;
   }

   public String getContent() {
      return this.content;
   }

   public String getRole() {
      return this.role;
   }

   public String getTime() {
      return this.time;
   }

   public AIFunctionCallConfirmation getFunctionConfirmation() {
      return this.functionConfirmation;
   }

   public AIFunctionCall getFunctionCall() {
      return this.functionCall;
   }

   public AIFunctionResult getFunctionResult() {
      return this.functionResult;
   }
}
