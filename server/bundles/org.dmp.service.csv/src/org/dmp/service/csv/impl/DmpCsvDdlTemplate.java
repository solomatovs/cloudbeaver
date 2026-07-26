/*
 * DMP CSV Import service.
 */
package org.dmp.service.csv.impl;

import org.jkiss.dbeaver.DBException;

import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * User-editable CREATE TABLE template (new-table mode). The server substitutes
 * the variables and executes the result as a single statement — the text is
 * deliberately neither parsed nor validated: what the user wrote is what runs.
 *
 * Variables:
 * <ul>
 *   <li>{@code ${table_path}} — full quoted target name (schema.table / db.table)</li>
 *   <li>{@code ${schema}} — quoted schema/database name only</li>
 *   <li>{@code ${table}} — quoted table name only</li>
 *   <li>{@code ${columns}} — "name TYPE" lines from the dialog's column table</li>
 *   <li>{@code ${columnNames}} — comma-separated quoted column names</li>
 *   <li>{@code ${firstColumn}} — quoted name of the first column</li>
 * </ul>
 */
public final class DmpCsvDdlTemplate {

    private DmpCsvDdlTemplate() {
    }

    /**
     * @param schemaRef already-quoted schema/database reference
     * @param quoteIdent target-specific identifier quoting (postgres " / clickhouse `)
     */
    public static String render(
        String template,
        String schemaRef,
        String tableName,
        Map<String, String> columns,
        UnaryOperator<String> quoteIdent
    ) throws DBException {
        if (columns.isEmpty()) {
            throw new DBException("No columns detected/provided for the new table");
        }

        StringBuilder columnLines = new StringBuilder();
        StringBuilder columnNames = new StringBuilder();
        String firstColumn = null;
        for (Map.Entry<String, String> column : columns.entrySet()) {
            String quoted = quoteIdent.apply(column.getKey());
            if (firstColumn == null) {
                firstColumn = quoted;
            } else {
                columnLines.append(",\n");
                columnNames.append(", ");
            }
            columnLines.append("    ").append(quoted).append(" ").append(column.getValue());
            columnNames.append(quoted);
        }

        String quotedTable = quoteIdent.apply(tableName);
        return template
            .replace("${table_path}", schemaRef + "." + quotedTable)
            .replace("${schema}", schemaRef)
            .replace("${table}", quotedTable)
            .replace("${columns}", columnLines.toString())
            .replace("${columnNames}", columnNames.toString())
            .replace("${firstColumn}", firstColumn == null ? "" : firstColumn);
    }
}
