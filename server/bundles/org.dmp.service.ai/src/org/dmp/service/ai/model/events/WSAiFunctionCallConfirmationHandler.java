package org.dmp.service.ai.model.events;

import org.dmp.ai.engine.AIChatConversation;
import org.dmp.ai.engine.AIChatMessage;
import org.dmp.ai.engine.AIChatSession;
import io.cloudbeaver.model.session.WebSession;
import org.dmp.service.ai.WebAIUtils;
import org.dmp.service.ai.usersettings.DmpAiUserContext;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.AIFunctionCall;
import org.jkiss.dbeaver.model.ai.AIFunctionCallConfirmation;
import org.jkiss.dbeaver.model.ai.AIToolboxManager;
import org.jkiss.dbeaver.model.ai.utils.AIUtils;
import org.jkiss.dbeaver.model.auth.SMSession;
import org.jkiss.dbeaver.model.websocket.event.WSClientEventHandler;

public class WSAiFunctionCallConfirmationHandler implements WSClientEventHandler<WSAiFunctionCallConfirmationClientEvent> {
   public static final Log log = Log.getLog(WSAiFunctionCallConfirmationHandler.class);

   public void handleEvent(SMSession session, WSAiFunctionCallConfirmationClientEvent event) throws DBException {
      if (session instanceof WebSession webSession) {
         // WS events arrive on non-request threads: bind the user for per-user AI settings
         DmpAiUserContext.runWithUser(webSession, () -> this.handleConfirmation(webSession, event));
      }
   }

   private void handleConfirmation(WebSession webSession, WSAiFunctionCallConfirmationClientEvent event) {
      try {
         doHandleConfirmation(webSession, event);
      } catch (DBException e) {
         webSession.addSessionError(e);
      }
   }

   private void doHandleConfirmation(WebSession webSession, WSAiFunctionCallConfirmationClientEvent event) throws DBException {
         AIChatSession chatSession = WebAIUtils.findAiChatSession(webSession);
         if (chatSession == null) {
            webSession.addSessionError(new DBException("Chat session '" + event.getConversationId() + "' not found."));
            return;
         }

         AIChatConversation conversation = chatSession.getConversation(event.getConversationId());
         if (conversation == null) {
            webSession.addSessionError(new DBException("Chat conversation '" + event.getConversationId() + "' not found"));
            return;
         }

         AIChatMessage message = conversation.getMessage(event.getMessageId());
         if (message == null || !(message.message().getConfirmation() instanceof AIFunctionCallConfirmation fcc)) {
            webSession.addSessionError(new DBException("Chat conversation confirmation '" + event.getMessageId() + "' not found"));
            return;
         }

         ArrayList var14 = new ArrayList();
         ArrayList approvedCalls = new ArrayList();
         List confirmedFunctions = event.getConfirmedFunctionCalls();
         List declinedFunctions = event.getDeclinedFunctionCalls();

         for (AIFunctionCall fc : fcc.getFunctionCalls()) {
            if (confirmedFunctions.contains(fc.getId().toString())) {
               approvedCalls.add(fc);
            } else if (declinedFunctions.contains(fc.getId().toString())) {
               var14.add(fc);
            }
         }

         chatSession.declineFunctionCalls(conversation, var14);
         if (approvedCalls.isEmpty()) {
            CompletableFuture<AIChatConversation> submission = WebAIUtils.scheduleConversationSubmission(
               webSession, chatSession, conversation, null, "Continue AI conversation"
            );
         } else {
            CompletableFuture<AIChatConversation> submission = WebAIUtils.scheduleConversationSubmission(
               webSession, chatSession, conversation, new AIFunctionCallConfirmation(approvedCalls), "Confirm function calls"
            );
            AIToolboxManager toolboxManager = chatSession.getAssistant().getToolboxManager();
            if (!var14.isEmpty() && !AIUtils.hasInformationFunctions(toolboxManager, approvedCalls)) {
               submission = submission.thenCompose(
                  ignored -> WebAIUtils.scheduleConversationSubmission(webSession, chatSession, conversation, null, "Continue AI conversation")
               );
            }
         }
   }
}
