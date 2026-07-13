package org.dmp.ai.engine.registry.mcp;

import java.util.Map;

public record HttpClientConfiguration(String url, Map<String, String> headers) {
}
