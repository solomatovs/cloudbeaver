package org.dmp.ai.engine.internal;

import org.eclipse.core.runtime.preferences.AbstractPreferenceInitializer;
import org.jkiss.dbeaver.model.ai.AISqlJoinRule;
import org.jkiss.dbeaver.model.preferences.DBPPreferenceStore;
import org.jkiss.dbeaver.runtime.DBWorkbench;

public class AIPreferenceInitializer extends AbstractPreferenceInitializer {
   public void initializeDefaultPreferences() {
      DBPPreferenceStore store = DBWorkbench.getPlatform().getPreferenceStore();
      store.setDefault("ai.enableSuggestion", true);
      store.setDefault("ai.joinRule", AISqlJoinRule.DEFAULT.name());
      store.setDefault("ai.streamMode", true);
      store.setDefault("ai.useConstraints", false);
      store.setDefault("ai.useForeignKeys", false);
      store.setDefault("ai.formatSqlQuery", false);
      store.setDefault("ai.sampleRowsCount", 10);
      store.setDefault("ai.maxSampleRowsCount", 200);
   }
}
