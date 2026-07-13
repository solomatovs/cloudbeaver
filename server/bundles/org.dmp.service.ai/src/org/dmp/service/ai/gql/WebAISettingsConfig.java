package org.dmp.service.ai.gql;

import java.util.Map;
import org.jkiss.dbeaver.model.data.json.JSONUtils;
import org.jkiss.utils.CommonUtils;

public class WebAISettingsConfig {
   private final String activeEngine;
   private final Boolean ragEnabled;
   private final String language;

   public WebAISettingsConfig(Map<String, Object> config) {
      this.activeEngine = JSONUtils.getString(config, "activeEngine");
      this.ragEnabled = CommonUtils.toBoolean(JSONUtils.getString(config, "ragEnabled"));
      this.language = JSONUtils.getString(config, "language");
   }

   public WebAISettingsConfig(String activeEngine, Boolean ragEnabled, String language) {
      this.activeEngine = activeEngine;
      this.ragEnabled = ragEnabled;
      this.language = language;
   }

   public String getActiveEngine() {
      return this.activeEngine;
   }

   public Boolean isRagEnabled() {
      return this.ragEnabled;
   }

   public String getLanguage() {
      return this.language;
   }
}
