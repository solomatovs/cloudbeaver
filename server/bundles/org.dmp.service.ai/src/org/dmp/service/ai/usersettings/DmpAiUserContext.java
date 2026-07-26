package org.dmp.service.ai.usersettings;

import io.cloudbeaver.model.session.WebSession;
import org.jkiss.code.Nullable;
import org.jkiss.dbeaver.model.ai.registry.AISettingsUserContext;

import java.util.concurrent.Callable;

/**
 * Binds the current CloudBeaver user to the executing thread so that
 * {@link DmpAiUserSettingsHolder} can resolve per-user AI settings from any code that
 * still reads them through the {@code AISettingsManager} singleton.
 * <p>
 * All AI entry points (GraphQL data fetchers, completion jobs, WS event handlers,
 * streaming callbacks) must run inside {@link #withUser}/{@link #runWithUser}.
 * A thread without a bound user gets empty settings (fail-safe: no engine configured,
 * no other user's credentials can leak).
 */
public final class DmpAiUserContext {

    // Storage lives in model.ai (AISettingsUserContext) so that AI engine internals can
    // re-bind the user around their own thread hops (scheduled jobs, streaming callbacks).

    private DmpAiUserContext() {
    }

    /**
     * Returns the user id bound to the current thread, or {@code null} if none
     * (anonymous session or a thread outside AI entry points).
     */
    @Nullable
    public static String getCurrentUserId() {
        return AISettingsUserContext.getCurrentUserId();
    }

    /**
     * Runs the action with the session's user bound to the current thread.
     * Anonymous sessions (no user id) run with no binding — settings stay empty.
     */
    public static <T> T withUser(@Nullable WebSession session, Callable<T> action) throws Exception {
        String userId = session == null ? null : session.getUserId();
        return withUserId(userId, action);
    }

    /**
     * Same as {@link #withUser} for actions that do not throw checked exceptions.
     */
    public static void runWithUser(@Nullable WebSession session, Runnable action) {
        String userId = session == null ? null : session.getUserId();
        AISettingsUserContext.withUser(userId, action);
    }

    /**
     * Runs the action with the explicit user id bound to the current thread.
     */
    public static <T> T withUserId(@Nullable String userId, Callable<T> action) throws Exception {
        Object[] result = new Object[1];
        Exception[] error = new Exception[1];
        AISettingsUserContext.withUser(userId, () -> {
            try {
                result[0] = action.call();
            } catch (Exception e) {
                error[0] = e;
            }
        });
        if (error[0] != null) {
            throw error[0];
        }
        @SuppressWarnings("unchecked")
        T typed = (T) result[0];
        return typed;
    }
}
