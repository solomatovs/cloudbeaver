/*
 * DMP CSV Import service.
 */
package org.dmp.service.csv.impl;

import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBPEvaluationContext;
import org.jkiss.dbeaver.model.DBUtils;
import org.jkiss.dbeaver.model.exec.DBCExecutionContext;
import org.jkiss.dbeaver.model.exec.DBCExecutionPurpose;
import org.jkiss.dbeaver.model.exec.DBCSession;
import org.jkiss.dbeaver.model.exec.DBCStatement;
import org.jkiss.dbeaver.model.exec.DBCStatementType;
import org.jkiss.dbeaver.model.exec.jdbc.JDBCSession;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.struct.DBSEntity;
import org.jkiss.dbeaver.model.struct.DBSObject;
import org.jkiss.dbeaver.model.struct.DBSObjectContainer;

import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.lang.reflect.Method;
import java.sql.Connection;

/**
 * PostgreSQL sink: binary passthrough of the uploaded file into
 * COPY ... FROM STDIN WITH (FORMAT csv, ...), optionally after CREATE TABLE.
 * The stream comes straight from the upload request — no temp file.
 */
public class DmpCsvPostgresTarget implements DmpCsvImportTarget {

    private static final Log log = Log.getLog(DmpCsvPostgresTarget.class);

    public static final String PROVIDER_ID = "postgresql";

    static final String DEFAULT_DDL_TEMPLATE = "CREATE TABLE ${table_path} (\n${columns}\n)";

    @Override
    public String defaultDdlTemplate() {
        return DEFAULT_DDL_TEMPLATE;
    }

    @Override
    public String quoteIdent(String name) {
        return '"' + name.replace("\"", "\"\"") + '"';
    }

    @Override
    public long importExisting(
        DBRProgressMonitor monitor,
        DBSEntity entity,
        DmpCsvImportSettings settings,
        InputStream stream
    ) throws Exception {
        String tableRef = DBUtils.getObjectFullName(entity, DBPEvaluationContext.DML);
        // the file usually carries only some of the table's columns, so COPY
        // must name them explicitly (a positional COPY demands every column)
        return copyIntoPostgres(monitor, entity, null, tableRef, columnList(settings), settings, stream);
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
        String tableRef = DBUtils.getObjectFullName(schema, DBPEvaluationContext.DML) + "." + quoteIdent(tableName);
        return copyIntoPostgres(monitor, schema, createTableDdl, tableRef, columnList(settings), settings, stream);
    }

    /**
     * COPY into an existing entity or a freshly created table.
     * @return number of copied rows
     */
    private long copyIntoPostgres(
        DBRProgressMonitor monitor,
        DBSObject target,
        String createTableDdl,
        String tableRef,
        String columnList,
        DmpCsvImportSettings settings,
        InputStream dataStream
    ) throws DBException, IOException {
        DBCExecutionContext context = DBUtils.getDefaultContext(target, false);
        try (DBCSession session = context.openSession(monitor, DBCExecutionPurpose.USER, "DMP CSV import (COPY)")) {
            if (settings.getDatestyle() != null) {
                executeSql(session, "SET datestyle = " + quoteLiteral(settings.getDatestyle()));
            }
            if (settings.getIntervalstyle() != null) {
                executeSql(session, "SET intervalstyle = " + quoteLiteral(settings.getIntervalstyle()));
            }
            if (createTableDdl != null) {
                log.info("DMP CSV import: " + createTableDdl);
                executeSql(session, createTableDdl);
            }

            String copySql = buildCopySql(tableRef, columnList, settings);
            log.info("DMP CSV import: " + copySql);

            try {
                Connection original = ((JDBCSession) session).getOriginal();
                return copyIn(original, copySql, stripBomIfNeeded(dataStream, settings));
            } catch (DBException | IOException e) {
                throw e;
            } catch (java.lang.reflect.InvocationTargetException e) {
                Throwable cause = e.getCause() != null ? e.getCause() : e;
                throw new DBException("COPY failed: " + cause.getMessage(), cause);
            } catch (Exception e) {
                throw new DBException("COPY failed: " + e, e);
            }
        }
    }

    /**
     * postgres has no utf-8-sig: drop the BOM prefix, feed the rest as UTF8.
     * Works on a non-seekable stream (the request socket).
     */
    static InputStream stripBomIfNeeded(InputStream stream, DmpCsvImportSettings settings) throws IOException {
        if (!settings.isUtf8Sig()) {
            return stream;
        }
        return stripBom(stream);
    }

    static InputStream stripBom(InputStream stream) throws IOException {
        PushbackInputStream pushback = new PushbackInputStream(stream, 3);
        byte[] bom = new byte[3];
        int read = pushback.readNBytes(bom, 0, 3);
        boolean hasBom = read == 3 && bom[0] == (byte) 0xEF && bom[1] == (byte) 0xBB && bom[2] == (byte) 0xBF;
        if (!hasBom && read > 0) {
            pushback.unread(bom, 0, read);
        }
        return pushback;
    }

    static void executeSql(DBCSession session, String sql) throws DBException {
        try (DBCStatement statement = session.prepareStatement(DBCStatementType.EXEC, sql, false, false, false)) {
            statement.executeStatement();
        }
    }

    private String buildCopySql(String tableRef, String columnList, DmpCsvImportSettings settings)
        throws DBException {
        StringBuilder sql = new StringBuilder("COPY ").append(tableRef);
        if (columnList != null && !columnList.isEmpty()) {
            sql.append(" (").append(columnList).append(")");
        }
        sql.append(" FROM STDIN WITH (FORMAT csv");
        if (settings.getDelimiter() != null) {
            sql.append(", DELIMITER ").append(quoteLiteral(settings.getDelimiter()));
        }
        if (settings.getQuote() != null) {
            sql.append(", QUOTE ").append(quoteLiteral(settings.getQuote()));
        }
        if (settings.getEscape() != null) {
            sql.append(", ESCAPE ").append(quoteLiteral(settings.getEscape()));
        }
        sql.append(", HEADER ").append(settings.hasHeader());
        if (settings.getNullString() != null) {
            sql.append(", NULL ").append(quoteLiteral(settings.getNullString()));
        }
        if (settings.getFileEncoding() != null) {
            String pgEncoding = settings.getPostgresEncoding();
            if (pgEncoding == null) {
                throw new DBException("File encoding '" + settings.getFileEncoding()
                    + "' is not supported by postgres COPY");
            }
            sql.append(", ENCODING ").append(quoteLiteral(pgEncoding));
        }
        sql.append(")");
        return sql.toString();
    }

    /**
     * pgjdbc CopyManager via reflection (the driver is loaded dynamically):
     * connection.getCopyAPI().copyIn(sql, stream).
     */
    private static long copyIn(Connection pgConnection, String sql, InputStream stream) throws Exception {
        Method getCopyAPI = pgConnection.getClass().getMethod("getCopyAPI");
        getCopyAPI.setAccessible(true);
        Object copyManager = getCopyAPI.invoke(pgConnection);
        Method copyInMethod = copyManager.getClass().getMethod("copyIn", String.class, InputStream.class);
        copyInMethod.setAccessible(true);
        return (long) copyInMethod.invoke(copyManager, sql, stream);
    }

    private String columnList(DmpCsvImportSettings settings) {
        StringBuilder list = new StringBuilder();
        for (String column : settings.getColumns().keySet()) {
            if (list.length() > 0) {
                list.append(", ");
            }
            list.append(quoteIdent(column));
        }
        return list.toString();
    }

    static String quoteLiteral(String value) {
        return "'" + value.replace("'", "''") + "'";
    }
}
