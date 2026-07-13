package org.dmp.ai.engine.quota;

import java.time.Instant;

public record QuotaStatus(boolean enabled, long used, long quota, long remaining, boolean exceeded, Instant resetAt, long embeddedTokens) {
   public static QuotaStatus EMPTY = new QuotaStatus(false, 0L, 0L, 0L, false, Instant.EPOCH, 0L);
}
