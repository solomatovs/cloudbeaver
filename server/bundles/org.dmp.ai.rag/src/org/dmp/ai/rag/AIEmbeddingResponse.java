package org.dmp.ai.rag;

import java.util.List;

public record AIEmbeddingResponse(List<float[]> vectors, int promptTokens, String modelName) {
}
