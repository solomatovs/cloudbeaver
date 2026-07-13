package org.dmp.ai.rag;

import java.util.List;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;

public class NoOpScopeSelector implements AIScopeSelector {
   @Override
   public RAGResponse select(
      DBRProgressMonitor monitor,
      String engineId,
      AIEmbeddingGenerator embeddingGenerator,
      AIEnginePropertiesEmbedding propertiesEmbedding,
      AIDatabaseContext originalContext,
      List<AIMessage> messages
   ) throws DBException {
      return RAGResponse.zero(originalContext);
   }
}
