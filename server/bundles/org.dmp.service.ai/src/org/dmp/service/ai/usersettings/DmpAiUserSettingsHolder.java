package org.dmp.service.ai.usersettings;

import io.cloudbeaver.utils.ServletAppUtils;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.ai.AISettings;
import org.jkiss.dbeaver.model.ai.registry.AISettingsManager;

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

    private final Map<String, AISettings> cache = new ConcurrentHashMap<>();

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
