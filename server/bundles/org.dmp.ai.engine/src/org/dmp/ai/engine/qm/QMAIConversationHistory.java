package org.dmp.ai.engine.qm;

import java.util.List;

public final class QMAIConversationHistory {
   private final String id;
   private String caption;
   private String promptGeneratorId;
   private final QMAIDataSource dataSource;
   private List<QMAIChatMessage> messages;
   private QMAIContext context;
   private final int nextMessageId;
   private final boolean deleted;

   public QMAIConversationHistory(
      String id,
      String caption,
      String generatorId,
      QMAIDataSource dataSource,
      List<QMAIChatMessage> messages,
      QMAIContext context,
      int nextMessageId,
      boolean deleted
   ) {
      this.id = id;
      this.caption = caption;
      this.promptGeneratorId = generatorId;
      this.dataSource = dataSource;
      this.messages = messages;
      this.context = context;
      this.nextMessageId = nextMessageId;
      this.deleted = deleted;
   }

   public String getId() {
      return this.id;
   }

   public String getCaption() {
      return this.caption;
   }

   public void setCaption(String caption) {
      this.caption = caption;
   }

   public String getPromptGeneratorId() {
      return this.promptGeneratorId;
   }

   public void setPromptGeneratorId(String promptGeneratorId) {
      this.promptGeneratorId = promptGeneratorId;
   }

   public QMAIDataSource getDataSource() {
      return this.dataSource;
   }

   public List<QMAIChatMessage> getMessages() {
      return this.messages;
   }

   public void setMessages(List<QMAIChatMessage> messages) {
      this.messages = messages;
   }

   public QMAIContext getContext() {
      return this.context;
   }

   public void setContext(QMAIContext context) {
      this.context = context;
   }

   public int getNextMessageId() {
      return this.nextMessageId;
   }

   public boolean isDeleted() {
      return this.deleted;
   }
}
