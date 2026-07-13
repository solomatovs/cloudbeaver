package org.dmp.ai.rag;

import org.jkiss.dbeaver.model.ai.AIMessageMeta;
import org.jkiss.dbeaver.model.ai.engine.AIDatabaseContext;

public record RAGResponse(AIDatabaseContext context, AIMessageMeta ragResponseMeta) {
   public static RAGResponse zero(AIDatabaseContext context) {
      return new RAGResponse(context, null);
   }
}
