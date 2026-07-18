package org.dmp.service.ai.model.events;

import java.util.UUID;
import org.jkiss.dbeaver.model.websocket.event.session.WSAbstractSessionEvent;
import org.jkiss.utils.CommonUtils;

public class WSAiChatMessageChunkEvent extends WSAbstractSessionEvent {
   private final String messageId;
   private final String conversationId;
   private final String chunk;
   private final boolean completed;
   // true when the chunk is a reasoning (chain-of-thought) delta rather than the answer text
   private final boolean reasoning;

   public WSAiChatMessageChunkEvent(UUID conversationId, int messageId, String chunk, boolean completed) {
      this(conversationId, messageId, chunk, completed, false);
   }

   public WSAiChatMessageChunkEvent(UUID conversationId, int messageId, String chunk, boolean completed, boolean reasoning) {
      super("cb_ai_chat_message_chunk", "cb_ai");
      this.messageId = CommonUtils.toString(messageId);
      this.conversationId = conversationId.toString();
      this.chunk = chunk;
      this.completed = completed;
      this.reasoning = reasoning;
   }

   public String getConversationId() {
      return this.conversationId;
   }

   public String getMessageId() {
      return this.messageId;
   }

   public String getChunk() {
      return this.chunk;
   }

   public boolean isCompleted() {
      return this.completed;
   }

   public boolean isReasoning() {
      return this.reasoning;
   }
}
