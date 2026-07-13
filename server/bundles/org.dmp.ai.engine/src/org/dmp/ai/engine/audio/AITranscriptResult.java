package org.dmp.ai.engine.audio;

import java.time.Duration;

public record AITranscriptResult(String text, AITranscriptResult.Usage usage) {
   public static record Usage(Duration duration) {
   }
}
