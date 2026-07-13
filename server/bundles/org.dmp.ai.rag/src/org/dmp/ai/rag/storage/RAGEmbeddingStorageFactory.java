package org.dmp.ai.rag.storage;

import org.dmp.ai.rag.RAGEmbeddingStorage;
import org.dmp.ai.rag.storage.pg.RAGPostgresAdapter;
import org.dmp.ai.rag.storage.sqlite.RAGSQLiteAdapter;
import java.time.Duration;
import java.util.Map;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.runtime.DBWorkbench;

public class RAGEmbeddingStorageFactory {
   public static final RAGEmbeddingStorageFactory INSTANCE = new RAGEmbeddingStorageFactory();
   private static final Map<RAGDatabaseConfiguration.DatabaseType, RAGDatabaseAdapter> ADAPTERS = Map.of(
      RAGDatabaseConfiguration.DatabaseType.POSTGRESQL, RAGPostgresAdapter.INSTANCE, RAGDatabaseConfiguration.DatabaseType.SQLITE, RAGSQLiteAdapter.INSTANCE
   );

   public RAGEmbeddingStorage createStorage(RAGDatabaseConfiguration configuration) throws DBException {
      RAGDatabaseAdapter adapter = ADAPTERS.get(configuration.getDatabaseType());
      if (adapter == null) {
         throw new DBException("Unsupported RAG database type: " + configuration.getDatabaseType() + ". Supported types: " + ADAPTERS.keySet());
      } else {
         RAGDatabase ragDatabase = new RAGDatabase(configuration, adapter.getExtensionsInitializer());
         ragDatabase.init();
         RAGEmbeddingStorage embeddingStorage = adapter.createEmbeddingStorage(ragDatabase);
         new RAGDatabaseCleanupJob(DBWorkbench.getPlatform(), embeddingStorage).schedule(Duration.ofMinutes(1L));
         return embeddingStorage;
      }
   }
}
