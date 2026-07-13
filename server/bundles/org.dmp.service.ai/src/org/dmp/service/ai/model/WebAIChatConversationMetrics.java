package org.dmp.service.ai.model;

import org.dmp.ai.engine.AIExtendedUsage;

public class WebAIChatConversationMetrics {
   private final int totalInputTokens;
   private final int totalOutputTokens;

   private WebAIChatConversationMetrics(int totalInputTokens, int totalOutputTokens) {
      this.totalInputTokens = totalInputTokens;
      this.totalOutputTokens = totalOutputTokens;
   }

   public int getTotalInputTokens() {
      return this.totalInputTokens;
   }

   public int getTotalOutputTokens() {
      return this.totalOutputTokens;
   }

   public static WebAIChatConversationMetrics from(AIExtendedUsage aiExtendedUsage) {
      return new WebAIChatConversationMetrics(aiExtendedUsage.totalInputTokens(), aiExtendedUsage.totalOutputTokens());
   }
}
