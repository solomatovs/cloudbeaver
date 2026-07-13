package org.dmp.ai.engine.engine.ollama.dto;

import java.util.ArrayList;
import java.util.List;
import org.jkiss.dbeaver.model.ai.AIMessage;

public record OllamaChatRequest(String model, List<OllamaChatMessage> messages, boolean stream, OllamaChatOptions options) {
   public static OllamaChatRequest.Builder builder() {
      return new OllamaChatRequest.Builder();
   }

   public static class Builder {
      private String model;
      private List<OllamaChatMessage> messages = new ArrayList<>();
      private boolean stream = false;
      private OllamaChatOptions options;

      public OllamaChatRequest.Builder model(String model) {
         this.model = model;
         return this;
      }

      public OllamaChatRequest.Builder addMessage(AIMessage daiMessage) {
         this.messages.add(new OllamaChatMessage(OllamaRole.from(daiMessage.getRole()), daiMessage.getContent()));
         return this;
      }

      public OllamaChatRequest.Builder addMessages(List<AIMessage> messageList) {
         for (AIMessage daiMessage : messageList) {
            this.addMessage(daiMessage);
         }

         return this;
      }

      public OllamaChatRequest.Builder stream(boolean stream) {
         this.stream = stream;
         return this;
      }

      public OllamaChatRequest.Builder options(double temperature, int contextSize) {
         this.options = new OllamaChatOptions(temperature, contextSize);
         return this;
      }

      public OllamaChatRequest build() {
         if (this.model != null && this.options != null) {
            return new OllamaChatRequest(this.model, this.messages, this.stream, this.options);
         } else {
            throw new IllegalStateException("Model and Options must be provided");
         }
      }
   }
}
