package org.dmp.service.ai.model;

import java.util.List;

public class WebAIToolsSettingsInfo {
   private final List<WebAIToolboxInfo> servers;
   private final boolean functionsEnabled;

   public WebAIToolsSettingsInfo(List<WebAIToolboxInfo> servers, boolean functionsEnabled) {
      this.servers = servers;
      this.functionsEnabled = functionsEnabled;
   }

   public List<WebAIToolboxInfo> getServers() {
      return this.servers;
   }

   public boolean isFunctionsEnabled() {
      return this.functionsEnabled;
   }
}
