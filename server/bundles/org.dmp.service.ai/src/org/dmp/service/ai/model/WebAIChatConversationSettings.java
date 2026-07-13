package org.dmp.service.ai.model;

import org.dmp.ai.engine.AIChatConversationSettings;
import io.cloudbeaver.model.session.WebSession;
import org.dmp.service.ai.WebAIUtils;
import java.util.List;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.ai.AIDatabaseScope;
import org.jkiss.dbeaver.model.app.DBPProject;

public class WebAIChatConversationSettings {
   private static final Log log = Log.getLog(WebAIChatConversationSettings.class);
   private final WebSession webSession;
   private final AIChatConversationSettings settings;
   private final DBPProject project;

   public WebAIChatConversationSettings(WebSession webSession, AIChatConversationSettings settings, DBPDataSourceContainer container) {
      this.webSession = webSession;
      this.settings = settings;
      this.project = container == null ? null : container.getProject();
   }

   public boolean isMetaTransferConfirmed() {
      return true;
   }

   public AIDatabaseScope getScope() {
      return this.settings.getScope();
   }

   public List<String> getCustomObjectIds() {
      if (this.project == null) {
         return List.of();
      } else {
         String[] customObjectIds = this.settings.getCustomObjectIds();
         return customObjectIds != null && customObjectIds.length != 0
            ? WebAIUtils.convertObjectIdsToNodePaths(this.webSession.getProgressMonitor(), this.project, customObjectIds)
            : List.of();
      }
   }
}
