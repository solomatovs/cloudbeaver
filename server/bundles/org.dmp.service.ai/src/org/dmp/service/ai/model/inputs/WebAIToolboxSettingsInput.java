package org.dmp.service.ai.model.inputs;

import java.util.List;
import java.util.Map;

public class WebAIToolboxSettingsInput {
   private String id;
   private Boolean enabled;
   private Map<String, Object> configuration;
   private List<WebAIFunctionSettingsInput> tools;

   public String getId() {
      return this.id;
   }

   public Boolean getEnabled() {
      return this.enabled;
   }

   public Map<String, Object> getConfiguration() {
      return this.configuration;
   }

   public List<WebAIFunctionSettingsInput> getTools() {
      return this.tools;
   }
}
