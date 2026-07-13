package org.dmp.ai.engine.engine.ollama;

import org.dmp.ai.engine.engine.ollama.dto.OllamaChatRequest;
import org.dmp.ai.engine.engine.ollama.dto.OllamaChatResponse;
import java.util.List;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.AIMessageType;
import org.jkiss.dbeaver.model.ai.AIUsage;
import org.jkiss.dbeaver.model.ai.engine.AIEngineRequest;
import org.jkiss.dbeaver.model.ai.engine.AIEngineResponse;
import org.jkiss.dbeaver.model.ai.engine.AIEngineResponseConsumer;
import org.jkiss.dbeaver.model.ai.engine.AIModel;
import org.jkiss.dbeaver.model.ai.engine.BaseCompletionEngine;
import org.jkiss.dbeaver.model.ai.utils.DisposableLazyValue;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;

public class OllamaCompletionEngine extends BaseCompletionEngine<OllamaProperties> {
   private final DisposableLazyValue<OllamaClient, DBException> client = new DisposableLazyValue<OllamaClient, DBException>() {
      protected OllamaClient initialize() {
         return new OllamaClient(((OllamaProperties)OllamaCompletionEngine.this.properties).getHostname());
      }

      protected void onDispose(OllamaClient disposedValue) {
         disposedValue.close();
      }
   };

   public OllamaCompletionEngine(OllamaProperties properties) {
      super(properties);
   }

   public List<AIModel> getModels(DBRProgressMonitor monitor) {
      return List.of();
   }

   public AIEngineResponse requestCompletion(DBRProgressMonitor monitor, AIEngineRequest request) throws DBException {
      OllamaChatRequest chatRequest = OllamaChatRequest.builder()
         .addMessages(request.getMessages())
         .options(((OllamaProperties)this.properties).getTemperature(), ((OllamaProperties)this.properties).getContextWindowSize())
         .model(((OllamaProperties)this.properties).getModel())
         .build();
      OllamaChatResponse chat = ((OllamaClient)this.client.getInstance()).chat(monitor, chatRequest);
      return new AIEngineResponse(AIMessageType.ASSISTANT, List.of(chat.message().content()), new AIUsage(chat.promptEvalCount(), 0, chat.evalCount(), 0));
   }

   public void requestCompletionStream(DBRProgressMonitor monitor, AIEngineRequest request, AIEngineResponseConsumer listener) throws DBException {
      OllamaChatRequest chatRequest = OllamaChatRequest.builder()
         .addMessages(request.getMessages())
         .options(((OllamaProperties)this.properties).getTemperature(), ((OllamaProperties)this.properties).getContextWindowSize())
         .model(((OllamaProperties)this.properties).getModel())
         .stream(true)
         .build();
      ((OllamaClient)this.client.getInstance()).createChatCompletionStream(monitor, chatRequest, listener);
   }

   public int getContextWindowSize(DBRProgressMonitor monitor) throws DBException {
      return ((OllamaProperties)this.properties).getContextWindowSize();
   }

   public void close() throws DBException {
      this.client.dispose();
   }
}
