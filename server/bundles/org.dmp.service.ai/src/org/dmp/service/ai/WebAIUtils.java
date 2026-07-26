package org.dmp.service.ai;

import org.dmp.ai.engine.AIChatConversation;
import org.dmp.ai.engine.AIChatConversationSettings;
import org.dmp.ai.engine.AIChatMessage;
import org.dmp.ai.engine.AIChatResponseConsumer;
import org.dmp.ai.engine.AIChatSession;
import io.cloudbeaver.model.session.WebSession;
import org.dmp.service.ai.model.WebAIMessage;
import org.dmp.service.ai.model.WebAiChatResponseConsumer;
import org.dmp.service.ai.model.events.WSAiChatMessageErrorEvent;
import org.dmp.service.ai.model.events.WSAiChatMessageEvent;
import org.dmp.service.ai.usersettings.DmpAiUserContext;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.DBUtils;
import org.jkiss.dbeaver.model.ai.AIConfirmation;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.app.DBPProject;
import org.jkiss.dbeaver.model.navigator.DBNDatabaseNode;
import org.jkiss.dbeaver.model.navigator.DBNNode;
import org.jkiss.dbeaver.model.navigator.DBNUtils;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.struct.DBSObject;
import org.jkiss.dbeaver.utils.RuntimeUtils;

public class WebAIUtils {
   private static final Log log = Log.getLog(WebAIUtils.class);
   private static final String AI_WAITING_ATTR = "ai.waiting.";
   // Safety net: if the completion job hangs (network stall, engine bug), the waiting flag
   // expires after this timeout so the conversation becomes usable again without a server restart.
   private static final long WAITING_RESPONSE_TIMEOUT_MS = TimeUnit.MINUTES.toMillis(10);

   public static List<String> convertObjectIdsToNodePaths(DBRProgressMonitor monitor, DBPProject project, String[] objectIds) {
      List<String> customObjectIdList = new ArrayList<>();

      for (String id : objectIds) {
         if (id != null && !id.isEmpty()) {
            try {
               DBSObject dbpObject = DBUtils.findObjectById(monitor, project, id);
               DBNDatabaseNode dbNode = DBNUtils.getNodeByObject(monitor, dbpObject, false);
               if (dbNode != null) {
                  customObjectIdList.add(dbNode.getNodeUri());
               }
            } catch (DBException var10) {
               log.error("Error finding object by ID: " + id, var10);
            }
         }
      }

      return customObjectIdList;
   }

   public static String[] convertNodePathsToObjectIds(WebSession session, DBPProject project, String[] nodePaths) {
      List<DBNNode> nodes = new ArrayList<>();

      for (String nodePath : nodePaths) {
         if (nodePath != null && !nodePath.isEmpty()) {
            try {
               DBNNode node = session.getNavigatorModelOrThrow().getNodeByPath(session.getProgressMonitor(), project, nodePath);
               if (node != null) {
                  nodes.add(node);
               }
            } catch (DBException var9) {
               log.error("Error finding object by ID: " + nodePath, var9);
            }
         }
      }

      return nodes.stream()
         .map(DBNDatabaseNode.class::cast)
         .<Object>map(DBNDatabaseNode::getValueObject)
         .map(DBSObject.class::cast)
         .map(DBUtils::getObjectFullId)
         .toArray(String[]::new);
   }

   public static AIChatSession findAiChatSession(WebSession webSession) {
      return (AIChatSession)webSession.getAttribute("ai_chat");
   }

   public static AIChatConversationSettings getConversationSettings(AIChatSession chatSession, AIChatConversation conversation) {
      DBPDataSourceContainer container = conversation.getDataSource();
      if (container == null) {
         return null;
      } else {
         AIChatConversationSettings settings = conversation.getCustomSettings();
         if (settings == null) {
            settings = new AIChatConversationSettings(chatSession, conversation);
            conversation.setCustomSettings(settings);
         }

         settings.loadDataSourceDefaults();
         chatSession.updateScopeSettingsIfNeeded(settings, container);
         return settings;
      }
   }

   public static CompletableFuture<AIChatConversation> scheduleConversationSubmission(
      WebSession webSession, AIChatSession aiChatSession, AIChatConversation conversation, AIConfirmation confirmation, String jobName
   ) {
      webSession.setAttribute(getWaitingAttr(conversation), System.currentTimeMillis());
      CompletableFuture<AIChatConversation> result = new CompletableFuture<>();
      RuntimeUtils.scheduleJob(
         jobName,
         // The job (and the reactor whenComplete callback) runs on non-request threads:
         // bind the session's user so per-user AI settings resolve there too.
         monitor -> DmpAiUserContext.runWithUser(webSession, () -> {
            try {
               AIChatResponseConsumer subscriber = new WebAiChatResponseConsumer(conversation, webSession, aiChatSession);
               aiChatSession.processAICompletion(monitor, conversation, subscriber, getConversationSettings(aiChatSession, conversation), confirmation)
                  .whenComplete((submittedConversation, error) -> DmpAiUserContext.runWithUser(webSession, () -> {
                     // Async (stream mode) completion: make sure the flag is gone once the turn is finished
                     webSession.removeAttribute(getWaitingAttr(conversation));
                     if (error != null) {
                        result.completeExceptionally(error);
                     } else {
                        result.complete(submittedConversation);
                     }
                  }));
            } catch (Throwable e) {
               // Any failure (not only DBException) must reset the waiting flag and notify the client
               log.error("Error processing AI completion", e);
               AIChatMessage errorMessage = conversation.addMessage(AIMessage.errorMessage(e));
               webSession.addSessionEvent(new WSAiChatMessageEvent(new WebAIMessage(errorMessage, conversation)));
               webSession.addSessionEvent(new WSAiChatMessageErrorEvent(conversation.getId(), errorMessage.id(), e));
               aiChatSession.notifyMessageAdd(conversation, errorMessage);
               result.completeExceptionally(e);
            } finally {
               webSession.removeAttribute(getWaitingAttr(conversation));
            }
         })
      );
      return result;
   }

   public static String getWaitingAttr(AIChatConversation conversation) {
      return "ai.waiting." + conversation.getId();
   }

   /**
    * Checks whether the conversation is waiting for an AI response.
    * A stale flag (older than {@link #WAITING_RESPONSE_TIMEOUT_MS}) is treated as expired and removed,
    * so a hung completion job cannot block the conversation forever.
    */
   public static boolean isWaitingForResponse(WebSession webSession, AIChatConversation conversation) {
      Object attr = webSession.getAttribute(getWaitingAttr(conversation));
      if (attr == null) {
         return false;
      }

      if (attr instanceof Long since && System.currentTimeMillis() - since > WAITING_RESPONSE_TIMEOUT_MS) {
         log.warn("AI waiting flag for conversation " + conversation.getId() + " expired, resetting");
         webSession.removeAttribute(getWaitingAttr(conversation));
         return false;
      }

      return true;
   }
}
