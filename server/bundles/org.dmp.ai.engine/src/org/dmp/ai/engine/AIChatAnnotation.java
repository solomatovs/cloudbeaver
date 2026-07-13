package org.dmp.ai.engine;

import java.util.UUID;
import org.eclipse.jface.text.source.Annotation;

public class AIChatAnnotation extends Annotation {
   private final UUID conversationId;

   public AIChatAnnotation(UUID conversationId) {
      this.conversationId = conversationId;
   }

   public UUID getConversationId() {
      return this.conversationId;
   }
}
