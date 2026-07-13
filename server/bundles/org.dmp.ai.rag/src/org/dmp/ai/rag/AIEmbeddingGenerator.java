package org.dmp.ai.rag;

import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;

public interface AIEmbeddingGenerator {
   AIEmbeddingResponse embedTexts(DBRProgressMonitor var1, AIEmbeddingRequest var2) throws DBException;
}
