package org.dmp.service.ai.model;

import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.ai.AIContextSettings;
import org.jkiss.dbeaver.model.ai.AIDatabaseScope;
import org.jkiss.dbeaver.model.meta.Property;

public class WebAIDataSourceSettings {
   private final AIContextSettings settings;
   private final String userOrigin;

   public WebAIDataSourceSettings(AIContextSettings settings, String userOrigin) {
      this.settings = settings;
      this.userOrigin = userOrigin;
   }

   @Property
   public boolean isMetaTransferConfirmed() {
      return this.settings.isMetaTransferConfirmed();
   }

   @Property
   public boolean isMcpEnabled() {
      return this.settings.isMcpEnabled();
   }

   @Property
   public String getMcpEndpoint() {
      // MCP integration is not supported in this fork; endpoint is always absent.
      return null;
   }

   @Property
   public AIDatabaseScope getScope() {
      return this.settings.getScope();
   }

   private DBPDataSourceContainer getDataSourceContainer() {
      return this.settings.getDataSourceContainer();
   }
}
