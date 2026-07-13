package org.dmp.ai.engine.quota;

import org.dmp.ai.engine.AIChatConversation;
import org.dmp.ai.engine.AIChatListener;
import org.dmp.ai.engine.AIChatMessage;
import org.dmp.ai.engine.qm.QMAIChatStorage;
import org.dmp.ai.engine.qm.QMAIMessageMeta;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.AIMessageMeta;
import org.jkiss.dbeaver.model.ai.AISettings;
import org.jkiss.dbeaver.model.ai.AIUsage;
import org.jkiss.dbeaver.model.ai.registry.AISettingsManager;
import org.jkiss.utils.LazyValue;

public class UserTokenQuotaService implements AIChatListener {
   private static final Duration QUOTA_REFRESH_INTERVAL = Duration.ofDays(1L);
   private static final ChronoUnit QUOTA_REFRESH_INTERVAL_UNIT = ChronoUnit.DAYS;
   private final Clock clock;
   private final LazyValue<QMAIChatStorage, DBException> chatStorage;
   private final Map<String, UserTokenQuotaService.CachedValue> totalInputTokenCountCache = new ConcurrentHashMap<>();

   public UserTokenQuotaService(Clock clock, LazyValue<QMAIChatStorage, DBException> chatStorage) {
      this.clock = clock;
      this.chatStorage = chatStorage;
   }

   public QuotaStatus getUserQuotaStatus(String sessionId, String engineId) throws DBException {
      UserQuotaSettings config = getConfig();
      if (config != null && config.enabled()) {
         Instant now = this.clock.instant();

         UserTokenQuotaService.CachedValue value;
         try {
            value = this.totalInputTokenCountCache.compute(engineId, (k, v) -> {
               if (v != null && !v.getCacheTime().isBefore(now.minus(QUOTA_REFRESH_INTERVAL))) {
                  return (UserTokenQuotaService.CachedValue)v;
               } else {
                  UserTokenQuotaService.TokenCount tokenCount = this.computeTotalInputTokenCount(sessionId, engineId, now);
                  return new UserTokenQuotaService.CachedValue(tokenCount.prompt, tokenCount.embedding);
               }
            });
         } catch (UserTokenQuotaService.UncheckedDBException var8) {
            throw var8.getCause();
         }

         long tokenLimit = config.engineToMaxTokens().getOrDefault(engineId, -1L);
         return new QuotaStatus(
            true,
            value.getPromptTokenCount(),
            tokenLimit,
            tokenLimit >= 0L ? Math.max(0L, tokenLimit - value.getPromptTokenCount()) : Long.MAX_VALUE,
            tokenLimit >= 0L && value.getPromptTokenCount() >= tokenLimit,
            now.plus(QUOTA_REFRESH_INTERVAL).truncatedTo(QUOTA_REFRESH_INTERVAL_UNIT),
            value.getEmbeddingTokenCount()
         );
      } else {
         return QuotaStatus.EMPTY;
      }
   }

   @Override
   public void messageAdded(AIChatConversation conversation, AIChatMessage message) {
      List<AIMessageMeta> meta = message.message().getMeta();
      if (meta != null) {
         for (AIMessageMeta messageMeta : meta) {
            String engineId = messageMeta.engineId();
            AIUsage usage = messageMeta.usage();
            this.totalInputTokenCountCache.computeIfPresent(engineId, (k, v) -> {
               String var4 = messageMeta.type();
               switch (var4) {
                  case "embedding":
                     v.addAndGetEmbeddingTokenCount((long)usage.totalInputTokens());
                     break;
                  case "prompt":
                     v.addAndGetPromptTokenCount((long)usage.totalInputTokens());
               }

               return (UserTokenQuotaService.CachedValue)v;
            });
         }
      }
   }

   private UserTokenQuotaService.TokenCount computeTotalInputTokenCount(String sessionId, String engineId, Instant now) {
      try {
         List<QMAIMessageMeta> historyMeta = ((QMAIChatStorage)this.chatStorage.getInstance())
            .getConversationHistoryMeta(sessionId, engineId, now.truncatedTo(QUOTA_REFRESH_INTERVAL_UNIT), now);
         long promptCount = historyMeta.stream()
            .filter(it -> it.type().equalsIgnoreCase("prompt"))
            .map(it -> (long)it.totalInputTokens())
            .reduce(0L, Long::sum);
         long embeddingCount = historyMeta.stream()
            .filter(it -> it.type().equalsIgnoreCase("embedding"))
            .map(it -> (long)it.totalInputTokens())
            .reduce(0L, Long::sum);
         return new UserTokenQuotaService.TokenCount(promptCount, embeddingCount);
      } catch (DBException var9) {
         throw new UserTokenQuotaService.UncheckedDBException(var9);
      }
   }

   private static UserQuotaSettings getConfig() {
      AISettings settings = AISettingsManager.getInstance().getSettings();
      Object props = settings.getProperty("ai.userQuota");
      return (UserQuotaSettings)AISettingsManager.READ_PROPS_GSON.fromJson(AISettingsManager.SAVE_PROPS_GSON.toJson(props), UserQuotaSettings.class);
   }

   private class CachedValue {
      private final AtomicLong promptTokenCount;
      private final AtomicLong embeddingTokenCount;
      private final Instant cacheTime;

      CachedValue(long promptTokenCount, long embeddingTokenCount) {
         this.promptTokenCount = new AtomicLong(promptTokenCount);
         this.embeddingTokenCount = new AtomicLong(embeddingTokenCount);
         this.cacheTime = UserTokenQuotaService.this.clock.instant();
      }

      long getPromptTokenCount() {
         return this.promptTokenCount.get();
      }

      long addAndGetPromptTokenCount(long delta) {
         return this.promptTokenCount.addAndGet(delta);
      }

      long getEmbeddingTokenCount() {
         return this.embeddingTokenCount.get();
      }

      long addAndGetEmbeddingTokenCount(long delta) {
         return this.embeddingTokenCount.addAndGet(delta);
      }

      Instant getCacheTime() {
         return this.cacheTime;
      }
   }

   private static record TokenCount(long prompt, long embedding) {
   }

   private static class UncheckedDBException extends RuntimeException {
      public UncheckedDBException(DBException cause) {
         super(cause);
      }

      public synchronized DBException getCause() {
         return (DBException)super.getCause();
      }
   }
}
