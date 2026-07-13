package org.dmp.ai.rag;

import java.time.Duration;

public record RAGResponseMeta(Duration timeSpent, int promptTokens) {
}
