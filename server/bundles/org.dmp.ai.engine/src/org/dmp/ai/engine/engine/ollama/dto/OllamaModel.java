package org.dmp.ai.engine.engine.ollama.dto;

import java.time.Instant;

public record OllamaModel(String name, Instant modifiedAt, long size, String digest, OllamaModelDetails details) {
}
