package org.dmp.ai.rag;

public record RAGPrefixRelevantRecordFilter(RAGObjectKey objectKey, float[] query, int topK) {
}
