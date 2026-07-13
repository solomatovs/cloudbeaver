package org.dmp.service.ai;

import org.dmp.ai.engine.AIChatConversation;
import org.dmp.ai.engine.AIChatConversationSettings;
import org.dmp.ai.engine.AIChatMessage;
import org.dmp.ai.engine.AIChatResponseConsumer;
import org.dmp.ai.engine.AIChatSession;
import io.cloudbeaver.model.session.WebSession;
import org.dmp.service.ai.model.WebAIMessage;
import org.dmp.service.ai.model.WebAiChatResponseConsumer;
import org.dmp.service.ai.model.events.WSAiChatMessageEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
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
      webSession.setAttribute(getWaitingAttr(conversation), true);
      CompletableFuture<AIChatConversation> result = new CompletableFuture<>();
      RuntimeUtils.scheduleJob(
         jobName,
         monitor -> {
            try {
               AIChatResponseConsumer subscriber = new WebAiChatResponseConsumer(conversation, webSession, aiChatSession);
               aiChatSession.processAICompletion(monitor, conversation, subscriber, getConversationSettings(aiChatSession, conversation), confirmation)
                  .whenComplete((submittedConversation, error) -> {
                     if (error != null) {
                        result.completeExceptionally(error);
                     } else {
                        result.complete(submittedConversation);
                     }
                  });
            } catch (DBException var11) {
               log.error("Error processing AI completion", var11);
               AIChatMessage errorMessage = conversation.addMessage(AIMessage.errorMessage(var11));
               webSession.addSessionEvent(new WSAiChatMessageEvent(new WebAIMessage(errorMessage, conversation)));
               aiChatSession.notifyMessageAdd(conversation, errorMessage);
            } finally {
               webSession.removeAttribute(getWaitingAttr(conversation));
            }
         }
      );
      return result;
   }

   public static String getWaitingAttr(AIChatConversation conversation) {
      return "ai.waiting." + conversation.getId();
   }
}
