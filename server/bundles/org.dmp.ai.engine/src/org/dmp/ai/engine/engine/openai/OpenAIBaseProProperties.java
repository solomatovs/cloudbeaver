package org.dmp.ai.engine.engine.openai;

import org.dmp.ai.rag.AIEnginePropertiesEmbedding;
import org.jkiss.dbeaver.model.ai.engine.openai.OpenAIBaseProperties;

public interface OpenAIBaseProProperties extends OpenAIBaseProperties, AIEnginePropertiesEmbedding {
   String DEFAULT_EMBEDDING_MODEL = "text-embedding-3-small";
   int DEFAULT_EMBEDDING_DIMENSION = 1536;

   String getTranscribeModel();
}
