package org.dmp.ai.engine.qm;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.jkiss.dbeaver.DBException;

public interface QMAIChatStorage {
   List<QMAIConversationHistory> findConversations(String var1) throws DBException;

   void saveConversation(String var1, QMAIConversationHistory var2) throws DBException;

   void appendMessages(String var1, List<QMAIChatMessage> var2) throws DBException;

   void deleteMessage(String var1, int var2) throws DBException;

   void extendContext(String var1, Set<QMAIContextObject> var2) throws DBException;

   void deleteConversation(String var1) throws DBException;

   void renameConversation(String var1, String var2) throws DBException;

   List<QMAIMessageMeta> getConversationHistoryMeta(UUID var1) throws DBException;

   List<QMAIMessageMeta> getConversationHistoryMeta(String var1, String var2, Instant var3, Instant var4) throws DBException;
}
