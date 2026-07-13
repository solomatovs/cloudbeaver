package org.dmp.ai.engine.engine.openai.client;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public record EmbeddingObjectList(String object, List<EmbeddingObject> data, EmbeddingObjectList.Usage usage) {
   public static record Usage(@SerializedName("prompt_tokens") int promptTokens, @SerializedName("total_tokens") int totalTokens) {
   }
}
