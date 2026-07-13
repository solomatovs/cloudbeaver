package org.dmp.ai.engine.engine.ollama.dto;

import org.jkiss.dbeaver.model.ai.AIMessageType;

public enum OllamaRole {
   USER,
   ASSISTANT,
   SYSTEM;

   public static OllamaRole from(AIMessageType role) {
      return switch (role) {
         case USER -> USER;
         case ASSISTANT -> ASSISTANT;
         case SYSTEM -> SYSTEM;
         default -> null;
      };
   }
}
