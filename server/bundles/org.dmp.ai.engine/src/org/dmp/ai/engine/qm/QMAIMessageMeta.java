package org.dmp.ai.engine.qm;

import java.time.Duration;

public record QMAIMessageMeta(
   String type,
   String engineId,
   String modelId,
   int systemPromptLength,
   Duration timeSpent,
   int totalInputTokens,
   int cachedTokens,
   int totalOutputTokens,
   int reasoningTokens
) {
}
