package org.dmp.ai.rag;

public record RAGEmbeddedRecord(RAGObjectKey key, long checksum, String modelName, float[] embedding) {
}
