package org.dmp.service.ai.model;

import org.dmp.ai.engine.AIChatConversation;
import org.dmp.ai.engine.AIChatMessage;
import org.dmp.ai.engine.AIChatResponseConsumer;
import org.dmp.ai.engine.AIChatSession;
import io.cloudbeaver.model.session.WebSession;
import org.dmp.service.ai.model.events.WSAiChatMessageChunkEvent;
import org.dmp.service.ai.model.events.WSAiChatMessageErrorEvent;
import org.dmp.service.ai.model.events.WSAiChatMessageEvent;
import org.dmp.service.ai.usersettings.DmpAiUserContext;
import java.util.List;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.AIMessageMeta;

public class WebAiChatResponseConsumer implements AIChatResponseConsumer {
   private final StringBuilder responseBuilder;
   private final AIChatConversation conversation;
   private final WebSession webSession;
   private final AIChatSession chatSession;
   // reasoning (chain-of-thought) is streamed in parallel and shown in a collapsible block
   private boolean messageStarted;

   public WebAiChatResponseConsumer(AIChatConversation conversation, WebSession webSession, AIChatSession chatSession) {
      this.conversation = conversation;
      this.webSession = webSession;
      this.chatSession = chatSession;
      this.responseBuilder = new StringBuilder();
   }

   // Emit the empty ASSISTANT placeholder once, on the first chunk (reasoning or answer),
   // so the client has a message to stream both the reasoning and the answer into.
   private void ensureMessageStarted() {
      if (!this.messageStarted) {
         this.messageStarted = true;
         AIChatMessage chatMessage = new AIChatMessage(this.conversation.getNextMessageId(), AIMessage.assistantMessage("", null));
         this.webSession.addSessionEvent(new WSAiChatMessageEvent(new WebAIMessage(chatMessage, this.conversation)));
      }
   }

   // All callbacks below are invoked from reactor (streaming) threads; bind the session's
   // user so any settings read down the stack (e.g. stats logging) resolves per-user.

   public void nextMessageChunk(String item) {
      DmpAiUserContext.runWithUser(this.webSession, () -> {
         this.ensureMessageStarted();
         this.responseBuilder.append(item);
         this.webSession.addSessionEvent(new WSAiChatMessageChunkEvent(this.conversation.getId(), this.conversation.getNextMessageId(), item, false));
      });
   }

   public void nextReasoningChunk(String item) {
      DmpAiUserContext.runWithUser(this.webSession, () -> {
         this.ensureMessageStarted();
         this.webSession.addSessionEvent(new WSAiChatMessageChunkEvent(this.conversation.getId(), this.conversation.getNextMessageId(), item, false, true));
      });
   }

   public void processFunctionCall(AIMessage fcMessage) {
      DmpAiUserContext.runWithUser(this.webSession, () -> {
         AIChatMessage chatMessage = this.conversation.addMessage(fcMessage);
         WebAIMessage webMessage = new WebAIMessage(chatMessage, this.conversation);
         this.webSession.addSessionEvent(new WSAiChatMessageEvent(webMessage));
         this.chatSession.notifyMessageAdd(this.conversation, chatMessage);
      });
   }

   public void warning(String message) {
      DmpAiUserContext.runWithUser(this.webSession, () -> {
         AIChatMessage chatMessage = this.conversation.addMessage(AIMessage.warningMessage(message));
         this.webSession.addSessionEvent(new WSAiChatMessageEvent(new WebAIMessage(chatMessage, this.conversation)));
      });
   }

   public void error(Throwable throwable) {
      DmpAiUserContext.runWithUser(this.webSession, () -> {
         AIChatMessage errorMessage = this.conversation.addMessage(AIMessage.errorMessage(throwable));
         if (this.responseBuilder.isEmpty()) {
            this.webSession.addSessionEvent(new WSAiChatMessageEvent(new WebAIMessage(errorMessage, this.conversation)));
         }

         // Always notify the client about the failure so it can reset the waiting state
         // (see BE-2: cb_ai_chat_message_error must be sent on any LLM error).
         this.webSession.addSessionEvent(new WSAiChatMessageErrorEvent(this.conversation.getId(), errorMessage.id(), throwable));
         this.chatSession.notifyMessageAdd(this.conversation, errorMessage);
      });
   }

   public void complete(List<AIMessageMeta> meta, boolean finishConversation) {
      DmpAiUserContext.runWithUser(this.webSession, () -> {
         if (!this.responseBuilder.isEmpty()) {
            AIChatMessage responseMessage = this.conversation.addMessage(AIMessage.assistantMessage(this.responseBuilder.toString(), meta));
            this.chatSession.notifyMessageAdd(this.conversation, responseMessage);
            this.webSession.addSessionEvent(new WSAiChatMessageChunkEvent(this.conversation.getId(), responseMessage.id(), null, true));
         }

         // Mirror AIChatSessionResponseConsumer: finish the conversation turn so that
         // AIChatConversation.finishFuture completes and pending submissions can be chained.
         this.conversation.promptProcessed(finishConversation);
      });
   }
}
