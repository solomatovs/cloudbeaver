package org.dmp.ai.engine.qm;

import java.time.Instant;
import java.util.List;
import org.jkiss.utils.CommonUtils;

public record QMAIChatMessage(
   int id,
   String content,
   String displayMessage,
   QMAIChatRole role,
   String functionCall,
   String functionResult,
   Instant timestamp,
   boolean deleted,
   List<QMAIMessageMeta> meta
) {
   @Override
   public String toString() {
      return this.role + " - " + (CommonUtils.isEmpty(this.displayMessage) ? this.content : this.displayMessage);
   }
}
