package org.dmp.ai.rag;

import org.jkiss.dbeaver.model.ai.engine.AIEngineProperties;

public interface AIEnginePropertiesEmbedding extends AIEngineProperties {
   String getEmbeddingModelName();

   default int getEmbeddingContextLimit() {
      return 8191;
   }

   default int getEmbeddingDimension() {
      return 1536;
   }

   default int getEmbeddingBatchSize() {
      return 200;
   }
}
