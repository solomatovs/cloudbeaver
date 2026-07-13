package org.dmp.ai.rag;

import java.util.List;

public record AIEmbeddingRequest(List<String> texts, AIEmbeddingPurpose purpose) {
}
