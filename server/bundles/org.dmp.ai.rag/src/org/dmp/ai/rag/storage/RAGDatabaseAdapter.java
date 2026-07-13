package org.dmp.ai.rag.storage;

import org.dmp.ai.rag.RAGEmbeddingStorage;

public interface RAGDatabaseAdapter {
   RAGDatabaseExtensionsInitializer getExtensionsInitializer();

   RAGEmbeddingStorage createEmbeddingStorage(RAGDatabase var1);
}
