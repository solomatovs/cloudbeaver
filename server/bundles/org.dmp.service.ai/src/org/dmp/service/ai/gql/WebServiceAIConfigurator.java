package org.dmp.service.ai.gql;

import io.cloudbeaver.model.app.ServletAppConfiguration;
import io.cloudbeaver.model.app.ServletApplication;
import io.cloudbeaver.model.app.ServletServerConfiguration;
import io.cloudbeaver.model.session.WebSession;
import io.cloudbeaver.service.DBWServiceServerConfigurator;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.websocket.event.WSWorkspaceConfigurationChangedEvent;

/**
 * AI settings are per-user (DMP_AI_USER_SETTINGS table) — server configuration changes
 * do not write any global AI configuration anymore. The global "AI Integration" feature
 * flag is applied by {@code DmpAiUserSettingsHolder} on every settings read, so here we
 * only broadcast the change event for clients to reload their state.
 */
public class WebServiceAIConfigurator implements DBWServiceServerConfigurator {
   public void configureServer(
      ServletApplication application, WebSession session, ServletServerConfiguration serverConfiguration, ServletAppConfiguration appConfig
   ) throws DBException {
      application.getEventController().addEvent(new WSWorkspaceConfigurationChangedEvent("ai-configuration.json", null, null));
   }

   public void migrateConfigurationIfNeeded(ServletApplication application) throws DBException {
   }

   public void reloadConfiguration(ServletAppConfiguration appConfig) throws DBException {
   }
}
