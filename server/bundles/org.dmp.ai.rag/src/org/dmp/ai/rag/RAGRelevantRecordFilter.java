package org.dmp.ai.rag;

import java.util.Collection;

public record RAGRelevantRecordFilter(Collection<RAGObjectKey> objectKeys, float[] query, int topK) {
}
