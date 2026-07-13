package org.dmp.ai.rag.storage.sqlite;

import org.dmp.ai.rag.RAGEmbeddingStorage;
import org.dmp.ai.rag.storage.RAGDatabase;
import org.dmp.ai.rag.storage.RAGDatabaseAdapter;
import org.dmp.ai.rag.storage.RAGDatabaseExtensionsInitializer;

public class RAGSQLiteAdapter implements RAGDatabaseAdapter {
   public static final RAGSQLiteAdapter INSTANCE = new RAGSQLiteAdapter();

   @Override
   public RAGDatabaseExtensionsInitializer getExtensionsInitializer() {
      return new RAGSQLiteExtensionsInitializer();
   }

   @Override
   public RAGEmbeddingStorage createEmbeddingStorage(RAGDatabase ragDatabase) {
      return new RAGSQLiteEmbeddingStorage(ragDatabase);
   }
}
