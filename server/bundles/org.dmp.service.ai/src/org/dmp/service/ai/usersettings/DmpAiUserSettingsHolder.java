package org.dmp.service.ai.usersettings;

import io.cloudbeaver.utils.ServletAppUtils;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.AIFunctionSettings;
import org.jkiss.dbeaver.model.ai.AISettings;
import org.jkiss.dbeaver.model.ai.registry.AISettingsManager;
import org.jkiss.dbeaver.model.data.json.JSONUtils;
import org.jkiss.utils.CommonUtils;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-user AI settings holder installed into {@code AISettingsManager} via
 * {@code setSettingsHolderProvider}. All ~20 existing consumers keep calling
 * {@code AISettingsManager.getSettings()} and transparently get the settings of the
 * user bound to the current thread by {@link DmpAiUserContext}.
 * <p>
 * There are no global settings anymore: each user configures their own engines,
 * URLs and keys; everything is persisted in the DMP_AI_USER_SETTINGS table of the
 * internal CloudBeaver database. The legacy workspace ai-configuration.json is not
 * read in the web application.
 * <p>
 * Fallback policy (security-relevant): a thread without a bound user gets a fresh
 * empty {@link AISettings} — no engine configured, so no other user's credentials
 * can ever be observed by construction.
 */
public final class DmpAiUserSettingsHolder implements AISettingsManager.AISettingsHolder {

    private static final Log log = Log.getLog(DmpAiUserSettingsHolder.class);

    public static final DmpAiUserSettingsHolder INSTANCE = new DmpAiUserSettingsHolder();

    /**
     * Tools/MCP (function) settings live INSIDE the user's AISettings as a JSON string
     * property — they end up in the same DMP_AI_USER_SETTINGS row.
     */
    public static final String TOOLS_CONFIG_PROPERTY = "ai.toolsConfig";

    private final Map<String, AISettings> cache = new ConcurrentHashMap<>();
    // Both caches share one owner so invalidation stays coherent between the
    // "Settings" and "Tools & MCP" sub-tabs (same user id keys).
    private final Map<String, AIFunctionSettings> functionSettingsCache = new ConcurrentHashMap<>();

    private DmpAiUserSettingsHolder() {
    }

    @Override
    public AISettings getSettings() {
        String userId = DmpAiUserContext.getCurrentUserId();
        if (userId == null) {
            return new AISettings();
        }
        AISettings settings = cache.computeIfAbsent(userId, this::loadSettings);
        // The global "AI Integration" feature flag stays server-wide; derive aiDisabled
        // on every read so toggling it applies without restart and without persisting.
        Boolean aiFeatureEnabled = isAiFeatureEnabled();
        if (aiFeatureEnabled != null) {
            settings.setAiDisabledSilently(!aiFeatureEnabled);
        }
        return settings;
    }

    @Override
    public void setSettings(AISettings settings) {
        String userId = DmpAiUserContext.getCurrentUserId();
        if (userId != null) {
            cache.put(userId, settings);
        }
    }

    @Override
    public void reset() {
        cache.clear();
        functionSettingsCache.clear();
    }

    /**
     * Returns the current user's tools/MCP (function) settings. The instance is stable
     * per user id — callers mutate it and then persist via {@link #saveFunctionSettings}.
     * Threads without a bound user get a fresh default instance (functions enabled,
     * like a fresh desktop install; there are no secrets here).
     */
    public AIFunctionSettings getFunctionSettings() {
        String userId = DmpAiUserContext.getCurrentUserId();
        if (userId == null) {
            return new AIFunctionSettings();
        }
        return functionSettingsCache.computeIfAbsent(userId, id -> parseFunctionSettings(getSettings()));
    }

    /**
     * Persists the user's tools/MCP settings inside their AISettings row.
     */
    public void saveFunctionSettings(AIFunctionSettings functionSettings) throws DBException {
        String userId = DmpAiUserContext.getCurrentUserId();
        if (userId == null) {
            throw new DBException("AI function settings can be saved only by an authenticated user");
        }
        AISettings settings = getSettings();
        settings.setProperty(TOOLS_CONFIG_PROPERTY, JSONUtils.GSON.toJson(functionSettings));
        saveSettings(settings);
        functionSettingsCache.put(userId, functionSettings);
    }

    private AIFunctionSettings parseFunctionSettings(AISettings settings) {
        String json = settings.getProperty(TOOLS_CONFIG_PROPERTY);
        if (!CommonUtils.isEmpty(json)) {
            try {
                AIFunctionSettings parsed = JSONUtils.GSON.fromJson(json, AIFunctionSettings.class);
                if (parsed != null) {
                    return parsed;
                }
            } catch (Exception e) {
                log.error("Error parsing user AI tools configuration, using defaults", e);
            }
        }
        return new AIFunctionSettings();
    }

    @Override
    public void saveSettings(AISettings settings) throws DBException {
        String userId = DmpAiUserContext.getCurrentUserId();
        if (userId == null) {
            throw new DBException("AI settings can be saved only by an authenticated user");
        }
        DmpAiUserSettingsStore.INSTANCE.save(userId, AISettingsManager.serializeSettings(settings));
        cache.put(userId, settings);
    }

    private AISettings loadSettings(String userId) {
        String content = null;
        try {
            content = DmpAiUserSettingsStore.INSTANCE.load(userId);
        } catch (DBException e) {
            log.error("Error loading AI settings for user '" + userId + "', using defaults", e);
        }
        return AISettingsManager.parseSettings(content);
    }

    private Boolean isAiFeatureEnabled() {
        try {
            return ServletAppUtils.getServletApplication().getAppConfiguration().isFeatureEnabled("ai");
        } catch (Exception e) {
            // Application not fully initialized yet — leave the flag as is
            return null;
        }
    }
}
