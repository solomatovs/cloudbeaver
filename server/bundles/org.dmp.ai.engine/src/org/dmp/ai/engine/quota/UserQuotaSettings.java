package org.dmp.ai.engine.quota;

import java.util.Map;

public record UserQuotaSettings(boolean enabled, Map<String, Long> engineToMaxTokens) {
}
