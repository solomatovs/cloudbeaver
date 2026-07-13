package org.dmp.ai.engine.engine.ollama;

import org.dmp.ai.engine.engine.ollama.dto.OllamaChatChunk;
import org.dmp.ai.engine.engine.ollama.dto.OllamaChatRequest;
import org.dmp.ai.engine.engine.ollama.dto.OllamaChatResponse;
import org.dmp.ai.engine.engine.ollama.dto.OllamaModel;
import org.dmp.ai.engine.engine.ollama.dto.OllamaModels;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.AIUsage;
import org.jkiss.dbeaver.model.ai.engine.AIEngineResponseChunk;
import org.jkiss.dbeaver.model.ai.engine.AIEngineResponseConsumer;
import org.jkiss.dbeaver.model.ai.engine.AbstractHttpAIClient;
import org.jkiss.dbeaver.model.ai.utils.AIHttpUtils;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.utils.GsonUtils.InstantIsoAdapter;

public class OllamaClient extends AbstractHttpAIClient {
   private static final Log log = Log.getLog(OllamaClient.class);
   private static final Duration TIMEOUT = Duration.ofSeconds(30L);
   private static final Gson GSON = new GsonBuilder()
      .setStrictness(Strictness.LENIENT)
      .serializeNulls()
      .registerTypeAdapter(Instant.class, new InstantIsoAdapter())
      .create();
   private final String baseUrl;

   public OllamaClient(String baseUrl) {
      this.baseUrl = baseUrl;
   }

   public List<OllamaModel> loadModels(DBRProgressMonitor monitor) throws DBException {
      HttpRequest request = HttpRequest.newBuilder()
         .header("Content-Type", "application/json")
         .uri(AIHttpUtils.resolve(this.baseUrl, new String[]{"/api/tags"}))
         .GET()
         .timeout(TIMEOUT)
         .build();
      return ((OllamaModels)GSON.fromJson(this.client.send(monitor, request), OllamaModels.class)).models();
   }

   public OllamaChatResponse chat(DBRProgressMonitor monitor, OllamaChatRequest chatRequest) throws DBException {
      HttpRequest request = HttpRequest.newBuilder()
         .header("Content-Type", "application/json")
         .uri(AIHttpUtils.resolve(this.baseUrl, new String[]{"/api/chat"}))
         .POST(BodyPublishers.ofString(GSON.toJson(chatRequest)))
         .timeout(TIMEOUT)
         .build();
      String responseJson = this.client.send(monitor, request);
      return (OllamaChatResponse)GSON.fromJson(responseJson, OllamaChatResponse.class);
   }

   protected DBException mapHttpError(int statusCode, String body) {
      log.debug("Ollama request failed: " + statusCode + ", " + body);
      return new DBException("Ollama request failed: " + AIHttpUtils.parseOpenAIStyleErrorMessage(body));
   }

   public void createChatCompletionStream(DBRProgressMonitor monitor, OllamaChatRequest completionRequest, AIEngineResponseConsumer listener) throws DBException {
      HttpRequest request = HttpRequest.newBuilder()
         .header("Content-Type", "application/json")
         .uri(AIHttpUtils.resolve(this.baseUrl, new String[]{"/api/chat"}))
         .POST(BodyPublishers.ofString(GSON.toJson(completionRequest)))
         .timeout(TIMEOUT)
         .build();
      this.client.sendAsync(request, line -> {
         try {
            OllamaChatChunk chunk = (OllamaChatChunk)GSON.fromJson(line, OllamaChatChunk.class);
            if (chunk.done()) {
               listener.usage(new AIUsage(chunk.promptEvalCount(), 0, chunk.evalCount(), 0));
               listener.completeBlock();
            } else {
               listener.nextChunk(new AIEngineResponseChunk(List.of(chunk.message().content())));
            }
         } catch (Exception var3x) {
            listener.error(var3x);
         }
      }, listener::error, listener::completeBlock);
   }
}
