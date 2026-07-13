package org.dmp.ai.engine.engine.ollama.dto;

import com.google.gson.annotations.SerializedName;

public record OllamaChatOptions(double temperature, @SerializedName("num_ctx") int numCtx) {
}
