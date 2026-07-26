/*
 * DMP CSV Import service.
 */
package org.dmp.service.csv.impl;

import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBUtils;
import org.jkiss.dbeaver.model.exec.DBCExecutionContext;
import org.jkiss.dbeaver.model.exec.DBCExecutionPurpose;
import org.jkiss.dbeaver.model.exec.DBCResultSet;
import org.jkiss.dbeaver.model.exec.DBCSession;
import org.jkiss.dbeaver.model.exec.DBCStatement;
import org.jkiss.dbeaver.model.exec.DBCStatementType;
import org.jkiss.dbeaver.model.exec.jdbc.JDBCSession;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.struct.DBSEntity;
import org.jkiss.dbeaver.model.struct.DBSObject;
import org.jkiss.dbeaver.model.struct.DBSObjectContainer;

import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

/**
 * ClickHouse sink: the raw upload stream goes into the HTTP body of a
 * client-v2 streaming insert — the same zero-copy shape as postgres COPY.
 *
 * The driver (clickhouse-jdbc 0.9.x, jdbc-v2) lives in its own classloader, so
 * everything is reached via reflection, mirroring the pgjdbc getCopyAPI() path:
 * ConnectionImpl.getClient() -> Client.insert(table, columns, stream, format,
 * settings). Format/dialect settings are passed as server settings
 * (format_csv_delimiter etc.); the stream is transcoded to UTF-8 on the fly
 * when the file is not UTF-8 (see {@link DmpCsvClickHouseUtf8Stream}).
 *
 * No transactions: on a mid-stream error the already-inserted rows stay.
 */
public class DmpCsvClickHouseTarget implements DmpCsvImportTarget {

    private static final Log log = Log.getLog(DmpCsvClickHouseTarget.class);

    public static final String PROVIDER_ID = "clickhouse";

    static final String DEFAULT_DDL_TEMPLATE =
        "CREATE TABLE ${table_path} (\n${columns}\n)\nENGINE = MergeTree\nORDER BY tuple()";

    @Override
    public String defaultDdlTemplate() {
        return DEFAULT_DDL_TEMPLATE;
    }

    @Override
    public String quoteIdent(String name) {
        return quoteChIdent(name);
    }

    static String quoteChIdent(String name) {
        return '`' + name.replace("\\", "\\\\").replace("`", "\\`") + '`';
    }

    @Override
    public long importExisting(
        DBRProgressMonitor monitor,
        DBSEntity entity,
        DmpCsvImportSettings settings,
        InputStream stream
    ) throws Exception {
        DBSObject parent = entity.getParentObject();
        String database = parent instanceof DBSObjectContainer ? parent.getName() : null;
        return insert(monitor, entity, database, entity.getName(), settings, stream);
    }

    @Override
    public long importNewTable(
        DBRProgressMonitor monitor,
        DBSObjectContainer schema,
        String tableName,
        String createTableDdl,
        DmpCsvImportSettings settings,
        InputStream stream
    ) throws Exception {
        DBCExecutionContext context = DBUtils.getDefaultContext(schema, false);
        try (DBCSession session = context.openSession(monitor, DBCExecutionPurpose.USER, "DMP CSV import (DDL)")) {
            log.info("DMP CSV import: " + createTableDdl);
            DmpCsvPostgresTarget.executeSql(session, createTableDdl);
        }
        return insert(monitor, schema, schema.getName(), tableName, settings, stream);
    }

    private long insert(
        DBRProgressMonitor monitor,
        DBSObject target,
        String database,
        String tableName,
        DmpCsvImportSettings settings,
        InputStream stream
    ) throws Exception {
        if (settings.getEscape() != null && !"\"".equals(settings.getEscape())) {
            // ClickHouse CSV escapes by doubling the quote char — there is no ESCAPE analog
            log.warn("DMP CSV import: escape character '" + settings.getEscape()
                + "' is ignored — ClickHouse CSV has no escape setting");
        }
        String delimiter = settings.getDelimiter();
        if (delimiter != null && delimiter.length() != 1) {
            throw new DBException("ClickHouse supports only a single-character CSV delimiter, got '" + delimiter + "'");
        }

        DBCExecutionContext context = DBUtils.getDefaultContext(target, false);
        try (DBCSession session = context.openSession(monitor, DBCExecutionPurpose.USER, "DMP CSV import (ClickHouse)")) {
            Connection original = ((JDBCSession) session).getOriginal();
            InputStream utf8Stream = DmpCsvClickHouseUtf8Stream.toUtf8(stream, settings.getFileEncoding());
            // the X-ClickHouse-Summary written_rows is unreliable for streamed
            // INSERTs (observed 0 on 26.x even with wait_end_of_query) — fall
            // back to a count() delta around the insert
            long countBefore = countRows(session, database, tableName);
            try {
                if (!hasStreamingClient(original)) {
                    throw new DBException("The ClickHouse driver of this connection does not expose the streaming"
                        + " client (clickhouse-jdbc 0.9+, jdbc-v2 is required)");
                }
                long written = insertViaClient(original, database, tableName, settings, utf8Stream);
                if (written > 0) {
                    return written;
                }
                long countAfter = countRows(session, database, tableName);
                return countBefore >= 0 && countAfter >= countBefore ? countAfter - countBefore : 0;
            } catch (DBException e) {
                throw e;
            } catch (InvocationTargetException | ExecutionException e) {
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                throw new DBException("ClickHouse insert failed: " + cause.getMessage(), cause);
            } catch (Exception e) {
                throw new DBException("ClickHouse insert failed: " + e, e);
            }
        }
    }

    /** @return row count of the target table, -1 if the query failed */
    private long countRows(DBCSession session, String database, String tableName) {
        String sql = "SELECT count() FROM "
            + (database == null ? "" : quoteIdent(database) + ".") + quoteIdent(tableName);
        try (DBCStatement statement = session.prepareStatement(DBCStatementType.QUERY, sql, false, false, false)) {
            if (statement.executeStatement()) {
                try (DBCResultSet resultSet = statement.openResultSet()) {
                    if (resultSet != null && resultSet.nextRow()) {
                        Object value = resultSet.getAttributeValue(0);
                        if (value instanceof Number number) {
                            return number.longValue();
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.debug("DMP CSV import: count() failed for " + tableName + ": " + e.getMessage());
        }
        return -1;
    }

    /** jdbc-v2 exposes the streaming client; the v1/legacy drivers do not. */
    private static boolean hasStreamingClient(Connection chConnection) {
        try {
            chConnection.getClass().getMethod("getClient");
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private List<String> quotedColumns(DmpCsvImportSettings settings) throws DBException {
        List<String> columns = new ArrayList<>();
        for (String column : settings.getColumns().keySet()) {
            columns.add(quoteIdent(column));
        }
        if (columns.isEmpty()) {
            throw new DBException("No columns detected/provided for the import");
        }
        return columns;
    }

    /**
     * client-v2 streaming insert via reflection (the driver sits in its own
     * classloader): connection.getClient().insert(table, columns, stream,
     * format, insertSettings).get().getWrittenRows().
     */
    private long insertViaClient(
        Connection chConnection,
        String database,
        String tableName,
        DmpCsvImportSettings settings,
        InputStream stream
    ) throws Exception {
        Method getClient = chConnection.getClass().getMethod("getClient");
        getClient.setAccessible(true);
        Object client = getClient.invoke(chConnection);

        ClassLoader driverClassLoader = chConnection.getClass().getClassLoader();
        Class<?> formatClass = Class.forName("com.clickhouse.data.ClickHouseFormat", true, driverClassLoader);
        Class<?> settingsClass =
            Class.forName("com.clickhouse.client.api.insert.InsertSettings", true, driverClassLoader);

        // plain CSV + skip_first_lines, NOT CSVWithNames: the column list drives a
        // positional mapping exactly like postgres COPY. CSVWithNames would map by
        // the header names from the file, which diverge from the dialog's columns
        // (transliteration/snake_case in new-table mode, user edits)
        boolean skipHeader = settings.hasHeader();
        @SuppressWarnings({"unchecked", "rawtypes"})
        Object format = Enum.valueOf((Class<Enum>) formatClass, "CSV");

        Object insertSettings = settingsClass.getConstructor().newInstance();
        Method serverSetting = settingsClass.getMethod("serverSetting", String.class, String.class);
        serverSetting.setAccessible(true);
        if (database != null) {
            Method setDatabase = settingsClass.getMethod("setDatabase", String.class);
            setDatabase.setAccessible(true);
            setDatabase.invoke(insertSettings, database);
        }
        if (settings.getDelimiter() != null) {
            serverSetting.invoke(insertSettings, "format_csv_delimiter", settings.getDelimiter());
        }
        if (settings.getNullString() != null) {
            serverSetting.invoke(insertSettings, "format_csv_null_representation", settings.getNullString());
        }
        if ("'".equals(settings.getQuote())) {
            serverSetting.invoke(insertSettings, "format_csv_allow_single_quotes", "1");
        }
        if (skipHeader) {
            serverSetting.invoke(insertSettings, "input_format_csv_skip_first_lines", "1");
        }
        // US/European dates go in as-is; the server parses them leniently
        serverSetting.invoke(insertSettings, "date_time_input_format", "best_effort");

        List<String> columns = quotedColumns(settings);

        Method insert = client.getClass()
            .getMethod("insert", String.class, List.class, InputStream.class, formatClass, settingsClass);
        insert.setAccessible(true);
        log.info("DMP CSV import: ClickHouse insert into " + (database == null ? "" : database + ".") + tableName
            + " (" + String.join(", ", columns) + ") FORMAT CSV" + (skipHeader ? " (skip header)" : ""));

        CompletableFuture<?> future = (CompletableFuture<?>) insert
            .invoke(client, quoteIdent(tableName), columns, stream, format, insertSettings);
        Object response = future.get();
        try {
            Method getWrittenRows = response.getClass().getMethod("getWrittenRows");
            getWrittenRows.setAccessible(true);
            return (long) getWrittenRows.invoke(response);
        } finally {
            if (response instanceof AutoCloseable closeable) {
                closeable.close();
            }
        }
    }
}
