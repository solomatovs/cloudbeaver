package org.dmp.ai.engine.qm;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.jkiss.dbeaver.DBException;

public class QMAIChatStorageInMemory implements QMAIChatStorage {
   /**
    * Process-wide chat storage singleton. In the Enterprise edition the chat storage was obtained
    * through the commercial service locator {@code com.dbeaver.model.qm.QMService /
    * QMServiceProvider}. In this fork that locator is replaced by this single in-memory instance.
    */
   private static final QMAIChatStorageInMemory INSTANCE = new QMAIChatStorageInMemory();

   public static QMAIChatStorageInMemory getInstance() {
      return INSTANCE;
   }

   private final Map<String, Map<String, QMAIConversationHistory>> conversations = new ConcurrentHashMap<>();

   @Override
   public List<QMAIConversationHistory> findConversations(String sessionId) throws DBException {
      return this.conversations.getOrDefault(sessionId, Map.of()).values().stream().sorted((o1, o2) -> {
         if (o1.getMessages().isEmpty() && o2.getMessages().isEmpty()) {
            return 0;
         } else if (o1.getMessages().isEmpty()) {
            return 1;
         } else {
            return o2.getMessages().isEmpty() ? -1 : o1.getMessages().getLast().timestamp().compareTo(o2.getMessages().getLast().timestamp());
         }
      }).toList();
   }

   @Override
   public void saveConversation(String sessionId, QMAIConversationHistory chat) throws DBException {
      this.conversations.computeIfAbsent(sessionId, k -> new ConcurrentHashMap<>()).put(chat.getId(), chat);
   }

   @Override
   public void appendMessages(String conversationId, List<QMAIChatMessage> messages) throws DBException {
      for (Map<String, QMAIConversationHistory> sessionConversations : this.conversations.values()) {
         QMAIConversationHistory chat = sessionConversations.get(conversationId);
         if (chat != null) {
            ArrayList<QMAIChatMessage> qmaiChatMessages = new ArrayList<>(chat.getMessages());
            qmaiChatMessages.addAll(messages);
            chat.setMessages(qmaiChatMessages);
            return;
         }
      }

      throw new DBException("Conversation not found: " + conversationId);
   }

   @Override
   public void deleteMessage(String conversationId, int messageId) throws DBException {
      for (Map<String, QMAIConversationHistory> sessionConversations : this.conversations.values()) {
         QMAIConversationHistory chat = sessionConversations.get(conversationId);
         if (chat != null) {
            List<QMAIChatMessage> messages = new ArrayList<>(chat.getMessages());
            messages.removeIf(message -> message.id() >= messageId);
            chat.setMessages(messages);
            return;
         }
      }

      throw new DBException("Conversation not found: " + conversationId);
   }

   @Override
   public void extendContext(String conversationId, Set<QMAIContextObject> extra) throws DBException {
      for (Map<String, QMAIConversationHistory> sessionConversations : this.conversations.values()) {
         QMAIConversationHistory chat = sessionConversations.get(conversationId);
         if (chat != null) {
            QMAIContext context = chat.getContext();
            Set<QMAIContextObject> currentObjects = new HashSet<>(context.getObjects());
            currentObjects.addAll(extra);
            chat.setContext(new QMAIContext(context.getContextJson(), currentObjects));
            return;
         }
      }

      throw new DBException("Conversation not found: " + conversationId);
   }

   @Override
   public void deleteConversation(String conversationId) throws DBException {
      for (Map<String, QMAIConversationHistory> sessionConversations : this.conversations.values()) {
         if (sessionConversations.remove(conversationId) != null) {
            return;
         }
      }

      throw new DBException("Conversation not found: " + conversationId);
   }

   @Override
   public void renameConversation(String conversationId, String newName) throws DBException {
      for (Map<String, QMAIConversationHistory> sessionConversations : this.conversations.values()) {
         QMAIConversationHistory chat = sessionConversations.get(conversationId);
         if (chat != null) {
            chat.setCaption(newName);
            return;
         }
      }

      throw new DBException("Conversation not found: " + conversationId);
   }

   @Override
   public List<QMAIMessageMeta> getConversationHistoryMeta(UUID conversationId) throws DBException {
      return List.of();
   }

   @Override
   public List<QMAIMessageMeta> getConversationHistoryMeta(String sessionId, String engineId, Instant from, Instant to) throws DBException {
      return List.of();
   }
}
