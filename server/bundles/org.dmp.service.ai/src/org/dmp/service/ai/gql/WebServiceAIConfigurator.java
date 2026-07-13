package org.dmp.service.ai.gql;

import io.cloudbeaver.model.app.ServletAppConfiguration;
import io.cloudbeaver.model.app.ServletApplication;
import io.cloudbeaver.model.app.ServletServerConfiguration;
import io.cloudbeaver.model.session.WebSession;
import io.cloudbeaver.service.DBWServiceServerConfigurator;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.AISettings;
import org.jkiss.dbeaver.model.ai.registry.AISettingsManager;
import org.jkiss.dbeaver.model.websocket.event.WSWorkspaceConfigurationChangedEvent;

public class WebServiceAIConfigurator implements DBWServiceServerConfigurator {
   public void configureServer(
      ServletApplication application, WebSession session, ServletServerConfiguration serverConfiguration, ServletAppConfiguration appConfig
   ) throws DBException {
      boolean aiDisabled = !appConfig.isFeatureEnabled("ai");
      if (!aiDisabled || AISettingsManager.isConfigExists()) {
         AISettings settings = AISettingsManager.getInstance().getSettings();
         settings.setAiDisabled(aiDisabled);
         AISettingsManager.getInstance().saveSettings();
         application.getEventController().addEvent(new WSWorkspaceConfigurationChangedEvent("ai-configuration.json", null, null));
      }
   }

   public void migrateConfigurationIfNeeded(ServletApplication application) throws DBException {
   }

   public void reloadConfiguration(ServletAppConfiguration appConfig) throws DBException {
   }
}
