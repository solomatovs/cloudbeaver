package org.dmp.service.ai.gql;

import org.jkiss.dbeaver.model.ai.registry.AIEngineDescriptor;
import org.jkiss.dbeaver.model.meta.Property;

public class WebAIEngine {
   private final AIEngineDescriptor descriptor;

   public WebAIEngine(AIEngineDescriptor descriptor) {
      this.descriptor = descriptor;
   }

   @Property
   public String getId() {
      return this.descriptor.getId();
   }

   @Property
   public String getName() {
      return this.descriptor.getLabel();
   }
}
