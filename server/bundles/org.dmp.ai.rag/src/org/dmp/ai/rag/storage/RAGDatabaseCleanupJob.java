package org.dmp.ai.rag.storage;

import org.dmp.ai.rag.RAGDataSourceKey;
import org.dmp.ai.rag.RAGEmbeddingStorage;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.app.DBPPlatform;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.runtime.PeriodicJob;

public class RAGDatabaseCleanupJob extends PeriodicJob {
   private static final Log log = Log.getLog(RAGDatabaseCleanupJob.class);
   private static final Duration CLEANUP_INTERVAL = Duration.ofDays(30L);
   private final RAGEmbeddingStorage storage;

   public RAGDatabaseCleanupJob(DBPPlatform platform, RAGEmbeddingStorage storage) {
      super("RAG DB data cleanup", platform, Duration.ofDays(1L));
      this.storage = storage;
   }

   protected void doJob(DBRProgressMonitor monitor) {
      log.debug("Starting RAG DB cleanup job");

      try {
         List<RAGDataSourceKey> staleDatasources = this.storage.findStaleDataSources(Instant.now().minus(CLEANUP_INTERVAL));
         if (staleDatasources.isEmpty()) {
            log.debug("No stale RAG datasources found");
            return;
         }

         this.storage.deleteByDatasourceIds(staleDatasources);
      } catch (Exception var3) {
         log.error("Error during RAG DB cleanup job", var3);
      }
   }
}
