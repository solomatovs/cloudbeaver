package org.dmp.service.ai.model;

import org.dmp.ai.engine.AIChatConversation;
import org.dmp.ai.engine.AIChatMessage;
import org.dmp.ai.engine.AIChatResponseConsumer;
import org.dmp.ai.engine.AIChatSession;
import io.cloudbeaver.model.session.WebSession;
import org.dmp.service.ai.model.events.WSAiChatMessageChunkEvent;
import org.dmp.service.ai.model.events.WSAiChatMessageErrorEvent;
import org.dmp.service.ai.model.events.WSAiChatMessageEvent;
import java.util.List;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.AIMessageMeta;

public class WebAiChatResponseConsumer implements AIChatResponseConsumer {
   private final StringBuilder responseBuilder;
   private final AIChatConversation conversation;
   private final WebSession webSession;
   private final AIChatSession chatSession;

   public WebAiChatResponseConsumer(AIChatConversation conversation, WebSession webSession, AIChatSession chatSession) {
      this.conversation = conversation;
      this.webSession = webSession;
      this.chatSession = chatSession;
      this.responseBuilder = new StringBuilder();
   }

   public void nextMessageChunk(String item) {
      if (this.responseBuilder.isEmpty()) {
         AIChatMessage chatMessage = new AIChatMessage(this.conversation.getNextMessageId(), AIMessage.assistantMessage("", null));
         this.webSession.addSessionEvent(new WSAiChatMessageEvent(new WebAIMessage(chatMessage, this.conversation)));
      }

      this.responseBuilder.append(item);
      this.webSession.addSessionEvent(new WSAiChatMessageChunkEvent(this.conversation.getId(), this.conversation.getNextMessageId(), item, false));
   }

   public void processFunctionCall(AIMessage fcMessage) {
      AIChatMessage chatMessage = this.conversation.addMessage(fcMessage);
      WebAIMessage webMessage = new WebAIMessage(chatMessage, this.conversation);
      this.webSession.addSessionEvent(new WSAiChatMessageEvent(webMessage));
      this.chatSession.notifyMessageAdd(this.conversation, chatMessage);
   }

   public void warning(String message) {
      AIChatMessage chatMessage = this.conversation.addMessage(AIMessage.warningMessage(message));
      this.webSession.addSessionEvent(new WSAiChatMessageEvent(new WebAIMessage(chatMessage, this.conversation)));
   }

   public void error(Throwable throwable) {
      AIChatMessage errorMessage = this.conversation.addMessage(AIMessage.errorMessage(throwable));
      if (this.responseBuilder.isEmpty()) {
         this.webSession.addSessionEvent(new WSAiChatMessageEvent(new WebAIMessage(errorMessage, this.conversation)));
      } else {
         this.webSession.addSessionEvent(new WSAiChatMessageErrorEvent(this.conversation.getId(), this.conversation.getNextMessageId(), throwable));
      }

      this.chatSession.notifyMessageAdd(this.conversation, errorMessage);
   }

   public void complete(List<AIMessageMeta> meta, boolean finishConversation) {
      if (!this.responseBuilder.isEmpty()) {
         AIChatMessage responseMessage = this.conversation.addMessage(AIMessage.assistantMessage(this.responseBuilder.toString(), meta));
         this.chatSession.notifyMessageAdd(this.conversation, responseMessage);
         this.webSession.addSessionEvent(new WSAiChatMessageChunkEvent(this.conversation.getId(), responseMessage.id(), null, true));
      }
   }
}
