package org.dmp.ai.rag.storage.pg;

import org.dmp.ai.rag.RAGEmbeddingStorage;
import org.dmp.ai.rag.storage.RAGDatabase;
import org.dmp.ai.rag.storage.RAGDatabaseAdapter;
import org.dmp.ai.rag.storage.RAGDatabaseExtensionsInitializer;

public class RAGPostgresAdapter implements RAGDatabaseAdapter {
   public static final RAGPostgresAdapter INSTANCE = new RAGPostgresAdapter();

   @Override
   public RAGDatabaseExtensionsInitializer getExtensionsInitializer() {
      return new RAGPostgresExtensionsInitializer();
   }

   @Override
   public RAGEmbeddingStorage createEmbeddingStorage(RAGDatabase ragDatabase) {
      return new RAGPostgresEmbeddingStorage(ragDatabase);
   }
}
