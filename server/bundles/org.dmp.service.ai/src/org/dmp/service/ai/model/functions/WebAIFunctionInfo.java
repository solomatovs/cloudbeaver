package org.dmp.service.ai.model.functions;

import io.cloudbeaver.WebServiceUtils;
import org.jkiss.dbeaver.model.ai.AIFunctionDescriptor;

public class WebAIFunctionInfo {
   private final transient AIFunctionDescriptor descriptor;

   public WebAIFunctionInfo(AIFunctionDescriptor descriptor) {
      this.descriptor = descriptor;
   }

   public String getId() {
      return this.descriptor.getFullId();
   }

   public String getName() {
      return this.descriptor.getName();
   }

   public String getDescription() {
      return this.descriptor.getAiDescription();
   }

   public boolean isSystem() {
      return this.descriptor.isSystem();
   }

   public String getIcon() {
      return WebServiceUtils.makeIconId(this.descriptor.getIcon());
   }
}
