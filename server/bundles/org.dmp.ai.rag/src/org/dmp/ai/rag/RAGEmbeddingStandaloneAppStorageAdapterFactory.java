package org.dmp.ai.rag;

import org.dmp.ai.rag.storage.RAGDatabaseConfiguration;
import org.dmp.ai.rag.storage.RAGEmbeddingStorageFactory;
import org.eclipse.core.runtime.IAdapterFactory;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.runtime.DBWorkbench;
import org.jkiss.utils.LazyValue;

public class RAGEmbeddingStandaloneAppStorageAdapterFactory implements IAdapterFactory {
   private static final Log log = Log.getLog(RAGEmbeddingStandaloneAppStorageAdapterFactory.class);
   public static final String SQLITE_DATABASE_NAME = "dbeaver-ai-rag.db";
   private static final LazyValue<RAGEmbeddingStorage, DBException> storageLazyValue = new LazyValue<RAGEmbeddingStorage, DBException>() {
      protected RAGEmbeddingStorage initialize() throws DBException {
         return RAGEmbeddingStandaloneAppStorageAdapterFactory.createStorage();
      }
   };

   public <T> T getAdapter(Object adaptableObject, Class<T> adapterType) {
      if (adapterType != RAGEmbeddingStorage.class) {
         return null;
      } else if (DBWorkbench.getPlatform().getApplication().isDistributed()) {
         return null;
      } else {
         try {
            return adapterType.cast(storageLazyValue.getInstance());
         } catch (DBException var4) {
            log.error("Error getting RAG embedding storage", var4);
            return null;
         }
      }
   }

   public Class<?>[] getAdapterList() {
      return new Class[]{RAGEmbeddingStorage.class};
   }

   private static RAGEmbeddingStorage createStorage() throws DBException {
      String url = "jdbc:sqlite:" + DBWorkbench.getPlatform().getWorkspace().getMetadataFolder().resolve("dbeaver-ai-rag.db");
      RAGDatabaseConfiguration configuration = new RAGDatabaseConfiguration();
      configuration.setDriver(RAGDatabaseConfiguration.SQLITE_DRIVER_ID.shortId());
      configuration.setUrl(url);
      return RAGEmbeddingStorageFactory.INSTANCE.createStorage(configuration);
   }
}
