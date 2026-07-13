package org.dmp.ai.engine.engine.openai.client;

import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.util.List;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.engine.openai.OpenAIClientResponses;
import org.jkiss.dbeaver.model.ai.engine.openai.OpenAiClientBase.HttpRequestFilter;
import org.jkiss.dbeaver.model.ai.utils.AIHttpUtils;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;

public class OpenAIClientPro extends OpenAIClientResponses {
   public OpenAIClientPro(String baseUrl, List<HttpRequestFilter> requestFilters) {
      super(baseUrl, requestFilters);
   }

   public EmbeddingObjectList embedTexts(DBRProgressMonitor monitor, List<String> texts, String model, int dimension) throws DBException {
      CreateEmbeddings createEmbeddingsDto = new CreateEmbeddings(texts, model, dimension, CreateEmbeddings.Encoding.FLOAT);
      HttpRequest request = HttpRequest.newBuilder()
         .uri(AIHttpUtils.resolve(this.baseUrl, new String[]{"embeddings"}))
         .POST(BodyPublishers.ofString(GSON.toJson(createEmbeddingsDto)))
         .timeout(TIMEOUT)
         .build();
      return (EmbeddingObjectList)GSON.fromJson(this.client.send(monitor, this.applyFilters(request)), EmbeddingObjectList.class);
   }
}
