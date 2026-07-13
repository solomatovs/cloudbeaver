package org.dmp.ai.rag;

import java.util.List;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.AIMessage;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;

public interface AIScopeSelector {
   RAGResponse select(
      DBRProgressMonitor var1, String var2, AIEmbeddingGenerator var3, AIEnginePropertiesEmbedding var4, AIDatabaseContext var5, List<AIMessage> var6
   ) throws DBException;
}
