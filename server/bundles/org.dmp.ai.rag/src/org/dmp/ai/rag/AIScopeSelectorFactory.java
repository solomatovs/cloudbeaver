package org.dmp.ai.rag;

import org.dmp.ai.rag.strategy.CustomScopeSelectionStrategy;
import org.dmp.ai.rag.strategy.GeneralSelectionStrategy;
import org.dmp.ai.rag.strategy.SelectionStrategy;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.AIDatabaseScope;
import org.jkiss.dbeaver.model.ai.impl.AISchemaGeneratorImpl;
import org.jkiss.dbeaver.runtime.DBWorkbench;
import org.jkiss.dbeaver.utils.GeneralUtils;

public class AIScopeSelectorFactory {
   private static final Log log = Log.getLog(AIScopeSelectorFactory.class);
   private final AISchemaGeneratorImpl schemaGenerator = new AISchemaGeneratorImpl();
   private static final AtomicReference<AIScopeSelector> CACHED_SCOPE_SELECTOR = new AtomicReference<>();
   private static final ExecutorService EXECUTOR_SERVICE = Executors.newFixedThreadPool(4, r -> {
      Thread thread = new Thread(r);
      thread.setName("ai-scope-selector-worker" + thread.threadId());
      thread.setDaemon(true);
      return thread;
   });

   public AIScopeSelector getScopeSelector() {
      return CACHED_SCOPE_SELECTOR.updateAndGet(existing -> existing != null ? existing : this.createScopeSelector());
   }

   private AIScopeSelector createScopeSelector() {
      RAGEmbeddingStorage embeddingStorage = (RAGEmbeddingStorage)GeneralUtils.adapt(DBWorkbench.getPlatform().getWorkspace(), RAGEmbeddingStorage.class);
      if (embeddingStorage == null) {
         log.info("No RAG embedding storage adapter found in the current workspace. Using NoOpScopeSelector.");
         return new NoOpScopeSelector();
      } else {
         try {
            RAGIndexBuilder indexBuilder = new RAGIndexBuilder(embeddingStorage, new RAGObjectDescriber(this.schemaGenerator), EXECUTOR_SERVICE);
            Map<AIDatabaseScope, SelectionStrategy> strategyMap = Map.of(
               AIDatabaseScope.CURRENT_SCHEMA,
               new GeneralSelectionStrategy(embeddingStorage),
               AIDatabaseScope.CURRENT_DATABASE,
               new GeneralSelectionStrategy(embeddingStorage),
               AIDatabaseScope.CURRENT_DATASOURCE,
               new GeneralSelectionStrategy(embeddingStorage),
               AIDatabaseScope.CUSTOM,
               new CustomScopeSelectionStrategy(embeddingStorage)
            );
            return new RAGScopeSelector(indexBuilder, strategyMap);
         } catch (Exception var4) {
            log.error("Error initializing RAG scope selector", var4);
            return new NoOpScopeSelector();
         }
      }
   }

   static {
      Runtime.getRuntime().addShutdownHook(new Thread(EXECUTOR_SERVICE::shutdownNow));
   }
}
