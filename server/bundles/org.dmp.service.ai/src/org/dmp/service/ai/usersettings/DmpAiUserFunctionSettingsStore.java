package org.dmp.service.ai.usersettings;

import org.jkiss.code.NotNull;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.ai.AIFunctionSettings;
import org.jkiss.dbeaver.model.ai.registry.AIToolboxRegistry;

/**
 * Per-user storage of tools/MCP (function) settings installed into
 * {@code AIToolboxRegistry} via {@code setFunctionSettingsProvider}. The registry stops
 * reading/writing the global ai-tools.json and resolves settings of the user bound to
 * the current thread instead; the data lives inside the user's AISettings row
 * (see {@link DmpAiUserSettingsHolder#TOOLS_CONFIG_PROPERTY}).
 */
public final class DmpAiUserFunctionSettingsStore implements AIToolboxRegistry.AIFunctionSettingsStore {

    public static final DmpAiUserFunctionSettingsStore INSTANCE = new DmpAiUserFunctionSettingsStore();

    private DmpAiUserFunctionSettingsStore() {
    }

    @NotNull
    @Override
    public AIFunctionSettings getSettings() {
        return DmpAiUserSettingsHolder.INSTANCE.getFunctionSettings();
    }

    @Override
    public void saveSettings(@NotNull AIFunctionSettings settings) throws DBException {
        DmpAiUserSettingsHolder.INSTANCE.saveFunctionSettings(settings);
    }
}
