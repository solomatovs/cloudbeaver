package org.dmp.ai.engine;

import java.util.List;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.AIMessageMeta;

class AIChatSessionResponseConsumer implements AIChatResponseConsumer {
   private static final Log log = Log.getLog(AIChatSessionResponseConsumer.class);
   final StringBuilder response;
   private final AIChatSession chatSession;
   private final AIChatConversation conversation;

   public AIChatSessionResponseConsumer(AIChatSession chatSession, AIChatConversation conversation) {
      this.chatSession = chatSession;
      this.conversation = conversation;
      this.response = new StringBuilder();
   }

   @Override
   public void nextMessageChunk(String item) {
      this.response.append(item);
      List<AIChatMessage> messages = this.conversation.getMessages();
      if (!messages.isEmpty()) {
         this.chatSession.notifyMessageChunkReceived(this.conversation, messages.getLast(), item);
      } else {
         log.warn("Message chunk in empty conversation");
      }
   }

   @Override
   public void processFunctionCall(AIMessage fcMessage) {
      this.addConversationMessage(fcMessage);
   }

   @Override
   public void warning(String message) {
      this.addConversationMessage(AIMessage.warningMessage(message));
   }

   @Override
   public void error(Throwable throwable) {
      this.addConversationMessage(AIMessage.errorMessage(throwable));
   }

   @Override
   public void complete(List<AIMessageMeta> meta, boolean finishConversation) {
      String assistantResponseText = this.response.toString();
      if (!assistantResponseText.isBlank()) {
         this.addConversationMessage(AIMessage.assistantMessage(assistantResponseText, meta));
      }

      this.conversation.promptProcessed(finishConversation);
   }

   private void addConversationMessage(AIMessage message) {
      AIChatMessage chatMessage = this.conversation.addMessage(message);
      this.chatSession.notifyMessageAdd(this.conversation, chatMessage);
   }
}
