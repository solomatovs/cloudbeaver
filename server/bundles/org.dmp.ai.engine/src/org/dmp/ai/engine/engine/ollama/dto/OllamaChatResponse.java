package org.dmp.ai.engine.engine.ollama.dto;

import com.google.gson.annotations.SerializedName;
import java.time.Instant;

public record OllamaChatResponse(
   String model,
   @SerializedName("created_at") Instant createdAt,
   OllamaChatMessage message,
   boolean done,
   @SerializedName("total_duration") long totalDuration,
   @SerializedName("load_duration") long loadDuration,
   @SerializedName("prompt_eval_count") int promptEvalCount,
   @SerializedName("prompt_eval_duration") long promptEvalDuration,
   @SerializedName("eval_count") int evalCount,
   @SerializedName("eval_duration") long evalDuration
) {
}
