/*
 * DMP CSV Import service.
 */
package org.dmp.service.csv.impl;

import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.model.struct.DBSEntity;
import org.jkiss.dbeaver.model.struct.DBSObjectContainer;

import java.io.InputStream;

/**
 * Database-specific sink of the streamed CSV import. The left side of the
 * pipeline (upload, analyzer, dialog, mutation) is shared; implementations
 * differ only in how the raw stream reaches the server (postgres COPY,
 * clickhouse Client.insert, ...).
 */
interface DmpCsvImportTarget {

    /** Import into an existing table (the open data grid). */
    long importExisting(
        DBRProgressMonitor monitor,
        DBSEntity entity,
        DmpCsvImportSettings settings,
        InputStream stream
    ) throws Exception;

    /** Execute the rendered CREATE TABLE DDL, then import into the new table. */
    long importNewTable(
        DBRProgressMonitor monitor,
        DBSObjectContainer schema,
        String tableName,
        String createTableDdl,
        DmpCsvImportSettings settings,
        InputStream stream
    ) throws Exception;

    /** Default CREATE TABLE template (see {@link DmpCsvDdlTemplate}). */
    String defaultDdlTemplate();

    /** Identifier quoting used for DDL template variables. */
    String quoteIdent(String name);
}
