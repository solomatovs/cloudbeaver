package org.dmp.ai.engine.engine.ollama.dto;

public record OllamaChatChunk(
   String model, String createdAt, OllamaChatMessage message, boolean done, int promptEvalCount, long promptEvalDuration, int evalCount, long evalDuration
) {
}
