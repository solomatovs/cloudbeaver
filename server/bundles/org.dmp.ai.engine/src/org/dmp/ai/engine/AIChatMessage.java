package org.dmp.ai.engine;

import org.jkiss.dbeaver.model.ai.AIMessage;

public record AIChatMessage(int id, AIMessage message, boolean pending) {
   public AIChatMessage(int id, AIMessage message) {
      this(id, message, false);
   }
}
