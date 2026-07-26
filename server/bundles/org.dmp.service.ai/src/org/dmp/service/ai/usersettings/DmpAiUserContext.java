package org.dmp.service.ai.usersettings;

import io.cloudbeaver.model.session.WebSession;
import org.jkiss.code.Nullable;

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

    private static final ThreadLocal<String> CURRENT_USER = new ThreadLocal<>();

    private DmpAiUserContext() {
    }

    /**
     * Returns the user id bound to the current thread, or {@code null} if none
     * (anonymous session or a thread outside AI entry points).
     */
    @Nullable
    public static String getCurrentUserId() {
        return CURRENT_USER.get();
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
        String previous = CURRENT_USER.get();
        setUser(userId);
        try {
            action.run();
        } finally {
            setUser(previous);
        }
    }

    /**
     * Runs the action with the explicit user id bound to the current thread.
     */
    public static <T> T withUserId(@Nullable String userId, Callable<T> action) throws Exception {
        String previous = CURRENT_USER.get();
        setUser(userId);
        try {
            return action.call();
        } finally {
            setUser(previous);
        }
    }

    private static void setUser(@Nullable String userId) {
        if (userId == null) {
            CURRENT_USER.remove();
        } else {
            CURRENT_USER.set(userId);
        }
    }
}
