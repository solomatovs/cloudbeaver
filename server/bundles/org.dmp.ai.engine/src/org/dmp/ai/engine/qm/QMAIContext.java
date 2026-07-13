package org.dmp.ai.engine.qm;

import java.util.Set;

public final class QMAIContext {
   private final String contextJson;
   private final Set<QMAIContextObject> objects;

   public QMAIContext(String contextJson, Set<QMAIContextObject> objects) {
      this.contextJson = contextJson;
      this.objects = objects;
   }

   public String getContextJson() {
      return this.contextJson;
   }

   public Set<QMAIContextObject> getObjects() {
      return this.objects;
   }
}
