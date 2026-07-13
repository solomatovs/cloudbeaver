package org.dmp.ai.engine.engine.openai.client;

public record EmbeddingObject(float[] embedding, int index, String object) {
}
