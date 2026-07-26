package org.dmp.service.ai.usersettings;

import io.cloudbeaver.service.security.EmbeddedSecurityControllerFactory;
import io.cloudbeaver.service.security.db.CBDatabase;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.model.exec.DBCException;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;

/**
 * Per-user AI settings storage in the CloudBeaver internal database.
 * <p>
 * One row per user; CONTENT holds the full settings JSON in the same format as the
 * legacy workspace {@code ai-configuration.json}. Secrets are stored as plain text —
 * exactly as the multiuser file-based storage did before.
 * <p>
 * Uses {@code Connection.prepareStatement()} deliberately — only {@code PreparedStatement}
 * is intercepted by {@code InternalProxyConnection} to substitute {@code {table_prefix}}.
 */
public class DmpAiUserSettingsStore {

    public static final DmpAiUserSettingsStore INSTANCE = new DmpAiUserSettingsStore();

    private DmpAiUserSettingsStore() {
    }

    /**
     * Opens a connection to the CloudBeaver internal database.
     */
    public static Connection openConnection() throws DBException {
        CBDatabase db = EmbeddedSecurityControllerFactory.getDbInstance();
        if (db == null) {
            throw new DBException("CloudBeaver internal database is not initialized yet");
        }
        try {
            return db.openConnection();
        } catch (SQLException e) {
            throw new DBCException("Error opening connection to internal database", e);
        }
    }

    /**
     * Creates the settings table if missing. Called once on service binding.
     * VARCHAR(1000000) works both in H2 and PostgreSQL (TEXT/CLOB are not portable).
     */
    public static void ensureSchema(Connection dbCon) throws SQLException {
        try (var stmt = dbCon.prepareStatement(
            "CREATE TABLE IF NOT EXISTS {table_prefix}DMP_AI_USER_SETTINGS (\n" +
            "    USER_ID     VARCHAR(128)     NOT NULL,\n" +
            "    CONTENT     VARCHAR(1000000) NOT NULL,\n" +
            "    UPDATE_TIME TIMESTAMP        DEFAULT CURRENT_TIMESTAMP NOT NULL,\n" +
            "    PRIMARY KEY (USER_ID) )"
        )) {
            stmt.execute();
        }
    }

    /**
     * Loads the settings JSON for the given user, or {@code null} if the user has none yet.
     */
    public String load(String userId) throws DBException {
        try (Connection dbCon = openConnection();
             var stmt = dbCon.prepareStatement(
                 "SELECT CONTENT FROM {table_prefix}DMP_AI_USER_SETTINGS WHERE USER_ID=?")) {
            stmt.setString(1, userId);
            try (var rs = stmt.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        } catch (SQLException e) {
            throw new DBException("Error loading AI settings for user '" + userId + "'", e);
        }
    }

    /**
     * Saves (inserts or updates) the settings JSON for the given user.
     */
    public void save(String userId, String content) throws DBException {
        try (Connection dbCon = openConnection()) {
            Timestamp now = new Timestamp(System.currentTimeMillis());
            int updated;
            try (var stmt = dbCon.prepareStatement(
                "UPDATE {table_prefix}DMP_AI_USER_SETTINGS SET CONTENT=?, UPDATE_TIME=? WHERE USER_ID=?")) {
                stmt.setString(1, content);
                stmt.setTimestamp(2, now);
                stmt.setString(3, userId);
                updated = stmt.executeUpdate();
            }
            if (updated == 0) {
                try (var stmt = dbCon.prepareStatement(
                    "INSERT INTO {table_prefix}DMP_AI_USER_SETTINGS (USER_ID, CONTENT, UPDATE_TIME) VALUES (?,?,?)")) {
                    stmt.setString(1, userId);
                    stmt.setString(2, content);
                    stmt.setTimestamp(3, now);
                    stmt.executeUpdate();
                } catch (SQLException insertError) {
                    // Concurrent insert of the same row: fall back to UPDATE
                    try (var stmt = dbCon.prepareStatement(
                        "UPDATE {table_prefix}DMP_AI_USER_SETTINGS SET CONTENT=?, UPDATE_TIME=? WHERE USER_ID=?")) {
                        stmt.setString(1, content);
                        stmt.setTimestamp(2, now);
                        stmt.setString(3, userId);
                        if (stmt.executeUpdate() == 0) {
                            throw insertError;
                        }
                    }
                }
            }
        } catch (SQLException e) {
            throw new DBException("Error saving AI settings for user '" + userId + "'", e);
        }
    }
}
