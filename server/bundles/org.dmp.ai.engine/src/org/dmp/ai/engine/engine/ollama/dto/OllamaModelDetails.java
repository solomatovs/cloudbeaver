package org.dmp.ai.engine.engine.ollama.dto;

record OllamaModelDetails(String format, String family, String[] families, String parameterSize, String quantizationLevel) {
}
