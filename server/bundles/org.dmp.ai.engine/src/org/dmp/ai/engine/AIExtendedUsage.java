package org.dmp.ai.engine;

import java.time.Duration;
import java.util.List;
import org.jkiss.dbeaver.model.ai.AIMessageMeta;

public record AIExtendedUsage(int totalInputTokens, int cachedTokens, int totalOutputTokens, int reasoningTokens, int embeddingTokens, Duration totalTime) {
   public static AIExtendedUsage from(List<AIMessageMeta> messageMetas) {
      int totalInputTokens = 0;
      int cachedTokens = 0;
      int totalOutputTokens = 0;
      int reasoningTokens = 0;
      int embeddingTokens = 0;
      Duration totalTime = Duration.ZERO;

      for (AIMessageMeta messageMeta : messageMetas) {
         totalTime = totalTime.plus(messageMeta.timeSpent());
         if (messageMeta.usage() != null) {
            if (messageMeta.type().equals("embedding")) {
               embeddingTokens += messageMeta.usage().totalInputTokens();
            } else {
               totalInputTokens += messageMeta.usage().totalInputTokens();
               cachedTokens += messageMeta.usage().cachedTokens();
               totalOutputTokens += messageMeta.usage().totalOutputTokens();
               reasoningTokens += messageMeta.usage().reasoningTokens();
            }
         }
      }

      return new AIExtendedUsage(totalInputTokens, cachedTokens, totalOutputTokens, reasoningTokens, embeddingTokens, totalTime);
   }
}
