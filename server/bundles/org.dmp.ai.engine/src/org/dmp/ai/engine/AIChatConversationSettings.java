package org.dmp.ai.engine;

import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.DBPDataSourceContainer;
import org.jkiss.dbeaver.model.ai.AIDataSourceSettings;
import org.jkiss.dbeaver.model.ai.AIContextSettings;
import org.jkiss.dbeaver.model.runtime.VoidProgressMonitor;

public class AIChatConversationSettings extends AIContextSettings {
   private final AIChatSession session;
   private final AIChatConversation conversation;

   public AIChatConversationSettings(AIChatSession session, AIChatConversation conversation) {
      this.session = session;
      this.conversation = conversation;
   }

   public DBPDataSourceContainer getDataSourceContainer() {
      return this.conversation.getDataSource();
   }

   public void saveSettings() throws DBException {
      DBPDataSourceContainer dataSource = this.conversation.getDataSource();
      if (dataSource != null) {
         AIDataSourceSettings dsSettings = new AIDataSourceSettings(dataSource);
         if (dsSettings.isMetaTransferConfirmed() != this.isMetaTransferConfirmed()) {
            dsSettings.setMetaTransferConfirmed(this.isMetaTransferConfirmed());
            dsSettings.saveSettings();
         }
      }

      this.session.saveConversationSettings(new VoidProgressMonitor(), this.conversation);
   }

   public void loadDataSourceDefaults() {
      DBPDataSourceContainer dataSourceContainer = this.getDataSourceContainer();
      if (dataSourceContainer != null) {
         AIDataSourceSettings dsSettings = new AIDataSourceSettings(dataSourceContainer);
         this.setMetaTransferConfirmed(dsSettings.isMetaTransferConfirmed());
      }
   }
}
