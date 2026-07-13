package org.dmp.service.ai.model.events;

import java.util.UUID;
import org.jkiss.dbeaver.model.websocket.event.session.WSAbstractSessionEvent;
import org.jkiss.utils.CommonUtils;

public class WSAiChatMessageErrorEvent extends WSAbstractSessionEvent {
   private final String messageId;
   private final String conversationId;
   private final String errorMessage;

   public WSAiChatMessageErrorEvent(UUID conversationId, int messageId, Throwable throwable) {
      super("cb_ai_chat_message_error", "cb_ai");
      this.conversationId = conversationId.toString();
      this.messageId = CommonUtils.toString(messageId);
      this.errorMessage = CommonUtils.getAllExceptionMessages(throwable);
   }

   public String getConversationId() {
      return this.conversationId;
   }

   public String getMessageId() {
      return this.messageId;
   }

   public String getErrorMessage() {
      return this.errorMessage;
   }
}
