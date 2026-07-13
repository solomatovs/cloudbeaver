package org.dmp.service.ai.model.events;

import java.util.List;
import org.jkiss.dbeaver.model.websocket.event.WSClientEvent;

public class WSAiFunctionCallConfirmationClientEvent extends WSClientEvent {
   public static final String ID = "cb_client_ai_function_call_confirmation";
   private final String conversationId;
   private final String messageId;
   private final List<String> confirmedFunctionCalls;
   private final List<String> declinedFunctionCalls;

   public WSAiFunctionCallConfirmationClientEvent(
      String conversationId, String messageId, List<String> confirmedFunctionCalls, List<String> declinedFunctionCalls
   ) {
      super("cb_client_ai_function_call_confirmation", "cb_ai");
      this.conversationId = conversationId;
      this.messageId = messageId;
      this.confirmedFunctionCalls = confirmedFunctionCalls;
      this.declinedFunctionCalls = declinedFunctionCalls;
   }

   public String getConversationId() {
      return this.conversationId;
   }

   public String getMessageId() {
      return this.messageId;
   }

   public List<String> getConfirmedFunctionCalls() {
      return this.confirmedFunctionCalls == null ? List.of() : this.confirmedFunctionCalls;
   }

   public List<String> getDeclinedFunctionCalls() {
      return this.declinedFunctionCalls == null ? List.of() : this.declinedFunctionCalls;
   }
}
