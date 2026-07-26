/*
 * DMP CSV Import service.
 */
package org.dmp.service.csv.impl;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The type detectors emit postgres types ("varchar(12) not null",
 * "timestamp(3) null", ...). For a ClickHouse target the analysis response
 * converts them once, so the dialog's column table shows (and the user edits)
 * real ClickHouse types, and the DDL template renders them verbatim.
 *
 * US/European dates deliberately stay DateTime64/Date32 — the import runs with
 * date_time_input_format=best_effort, and a value the server cannot parse
 * surfaces as an insert error for the user to fix in the column table.
 */
final class DmpCsvClickHouseTypes {

    private static final Pattern TYPE_PATTERN =
        Pattern.compile("^([a-z ]+?)\\s*(?:\\(([^)]*)\\))?$");

    private DmpCsvClickHouseTypes() {
    }

    static Map<String, String> mapColumns(Map<String, String> pgColumns) {
        Map<String, String> mapped = new LinkedHashMap<>();
        for (Map.Entry<String, String> column : pgColumns.entrySet()) {
            mapped.put(column.getKey(), mapType(column.getValue()));
        }
        return mapped;
    }

    /**
     * "varchar(12) null" -> "Nullable(String)", "integer not null" -> "Int32", ...
     * Unknown input is left as the user wrote it (the dialog may already contain
     * hand-edited ClickHouse types).
     */
    static String mapType(String pgType) {
        String type = pgType == null ? "" : pgType.trim();
        boolean nullable = false;
        String lower = type.toLowerCase(Locale.ROOT);
        if (lower.endsWith(" not null")) {
            type = type.substring(0, type.length() - " not null".length()).trim();
        } else if (lower.endsWith(" null")) {
            nullable = true;
            type = type.substring(0, type.length() - " null".length()).trim();
        }

        Matcher matcher = TYPE_PATTERN.matcher(type.toLowerCase(Locale.ROOT));
        if (!matcher.matches()) {
            return pgType;
        }
        String base = matcher.group(1).trim();
        String args = matcher.group(2);

        String chType = switch (base) {
            case "varchar", "text", "char" -> "String";
            case "smallint" -> "Int16";
            case "integer", "int" -> "Int32";
            case "bigint" -> "Int64";
            case "decimal", "numeric" -> "Decimal(" + (args == null ? "38, 9" : args) + ")";
            case "real" -> "Float32";
            case "double precision" -> "Float64";
            case "boolean" -> "Bool";
            case "uuid" -> "UUID";
            case "date" -> "Date32";
            case "timestamp" -> "DateTime64(" + (args == null ? "0" : args) + ")";
            case "timestamptz" -> "DateTime64(" + (args == null ? "0" : args) + ", 'UTC')";
            // no time-of-day / interval / json types in ClickHouse -> String
            case "time", "interval", "json" -> "String";
            default -> null;
        };
        if (chType == null) {
            return pgType;
        }
        return nullable ? "Nullable(" + chType + ")" : chType;
    }
}
