package org.dmp.ai.engine;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.AIMessageMeta;
import org.jkiss.dbeaver.model.ai.AIPromptGenerator;
import org.jkiss.dbeaver.model.ai.prompt.AIPromptGenerateSql;
import org.jkiss.utils.CommonUtils;
import org.jkiss.utils.StringUtils;

public class AIChatConversation {
   private static final int MAX_CAPTION_LENGTH = 64;
   private static final int PENDING_MESSAGE_ID = -1;
   private final UUID uuid;
   private String caption;
   private final AIPromptGenerator promptGenerator;
   private final List<AIChatMessage> messages;
   private final DBPDataSourceContainer container;
   private final LocalDateTime time;
   private AIChatConversationSettings customSettings;
   private int nextMessageId;
   private AIChatConversation.State state = AIChatConversation.State.NONE;
   private CompletableFuture<AIChatConversation> finishFuture;

   public AIChatConversation(String caption, AIPromptGenerator promptGenerator, List<AIChatMessage> messages, DBPDataSourceContainer container) {
      this(UUID.randomUUID(), caption, promptGenerator, messages, container, 0);
   }

   public AIChatConversation(String caption, AIPromptGenerator promptGenerator, DBPDataSourceContainer container) {
      this(caption, promptGenerator, List.of(), container);
   }

   public AIChatConversation(
      UUID uuid, String caption, AIPromptGenerator promptGenerator, List<AIChatMessage> messages, DBPDataSourceContainer container, int nextMessageId
   ) {
      this.uuid = uuid;
      this.caption = StringUtils.truncateToSpace(caption, 64);
      this.promptGenerator = promptGenerator;
      this.container = container;
      this.messages = new ArrayList<>(messages);
      this.time = messages.isEmpty() ? LocalDateTime.now() : messages.getLast().message().getTime();
      this.nextMessageId = nextMessageId;
   }

   public UUID getId() {
      return this.uuid;
   }

   public String getCaption() {
      return this.caption;
   }

   public void setCaption(String caption) {
      this.caption = StringUtils.truncateToSpace(caption, 64);
   }

   public AIPromptGenerator getPromptGenerator() {
      return this.promptGenerator;
   }

   public List<AIChatMessage> getMessages() {
      return this.messages.stream().filter(message -> !message.pending()).toList();
   }

   public AIChatMessage getMessage(String messageId) {
      int intId = CommonUtils.toInt(messageId);

      for (int i = this.messages.size(); i > 0; i--) {
         AIChatMessage message = this.messages.get(i - 1);
         if (!message.pending() && message.id() == intId) {
            return message;
         }
      }

      return null;
   }

   public AIChatMessage addMessage(AIMessage message) {
      if (this.getMessages().isEmpty() && this.promptGenerator instanceof AIPromptGenerateSql) {
         String displayMessage = message.getRawDisplayMessage();
         String newCaption;
         if (!CommonUtils.isEmpty(displayMessage)) {
            newCaption = displayMessage;
         } else {
            newCaption = message.getContent();
         }

         this.caption = StringUtils.truncateToSpace(newCaption, 64);
      }

      AIChatMessage chatMessage = new AIChatMessage(this.nextMessageId, message);
      this.nextMessageId++;
      this.messages.add(chatMessage);
      return chatMessage;
   }

   public boolean removeMessage(AIChatMessage message) {
      return this.messages.remove(message);
   }

   public void clearMessages() {
      this.messages.clear();
   }

   public void clearMessagesAfter(AIChatMessage message) {
      int index = this.messages.indexOf(message);

      while (this.messages.size() > index) {
         this.messages.removeLast();
      }
   }

   public void addPendingDeclinedFunctionCallMessages(List<AIMessage> messages) {
      for (AIMessage message : messages) {
         this.messages.add(new AIChatMessage(-1, message, true));
      }
   }

   public List<AIMessage> getPendingDeclinedFunctionCallMessages() {
      return this.messages.stream().filter(AIChatMessage::pending).map(AIChatMessage::message).toList();
   }

   public void clearPendingDeclinedFunctionCallMessages() {
      this.messages.removeIf(AIChatMessage::pending);
   }

   public AIExtendedUsage computeUsage() {
      List<AIMessageMeta> messageMetas = this.getMessages()
         .stream()
         .map(AIChatMessage::message)
         .<List>map(AIMessage::getMeta)
         .filter(Objects::nonNull)
         .flatMap(Collection::stream)
         .toList();
      return AIExtendedUsage.from(messageMetas);
   }

   public DBPDataSourceContainer getDataSource() {
      return this.container;
   }

   public int getNextMessageId() {
      return this.nextMessageId;
   }

   public LocalDateTime getTime() {
      return this.time;
   }

   public AIChatConversationSettings getCustomSettings() {
      return this.customSettings;
   }

   public void setCustomSettings(AIChatConversationSettings customSettings) {
      this.customSettings = customSettings;
   }

   public LocalDateTime getLastMessageTime() {
      List<AIChatMessage> messages = this.getMessages();
      // Fall back to the conversation creation time (not LocalDateTime.MIN) so that a freshly
      // created conversation without messages sorts as the newest one in the history listing
      // (EE shows the current conversation on top) instead of dropping to the very bottom.
      return messages.isEmpty() ? this.time : messages.getLast().message().getTime();
   }

   public boolean isTemporary() {
      return this.getDataSource() != null && this.getDataSource().isTemporary();
   }

   public AIChatConversation.State getState() {
      return this.state;
   }

   public boolean isActive() {
      return switch (this.state) {
         case STARTED, IDLE -> true;
         default -> false;
      };
   }

   public CompletableFuture<AIChatConversation> startConversation() {
      if (this.finishFuture == null) {
         this.finishFuture = new CompletableFuture<>();
      }

      this.state = AIChatConversation.State.STARTED;
      return this.finishFuture;
   }

   public void promptProcessed(boolean finishConversation) {
      this.state = finishConversation ? AIChatConversation.State.FINISHED : AIChatConversation.State.IDLE;
      if (finishConversation && this.finishFuture != null) {
         this.finishFuture.complete(this);
         this.finishFuture = null;
      }
   }

   public void cancelConversation() {
      this.state = AIChatConversation.State.CANCELED;
      if (this.finishFuture != null) {
         this.finishFuture.cancel(true);
         this.finishFuture = null;
      }
   }

   @Override
   public String toString() {
      return "AIChatConversation[uuid="
         + this.uuid
         + ", caption="
         + this.caption
         + ", promptGenerator="
         + this.promptGenerator.generatorId()
         + ", messages="
         + this.messages
         + ", container="
         + this.container
         + "]";
   }

   public static enum State {
      NONE,
      STARTED,
      IDLE,
      FINISHED,
      CANCELED;
   }
}
