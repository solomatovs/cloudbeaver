/*
 * DMP CSV Import service.
 */
package org.dmp.service.csv.impl;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Typed view over the settings map sent by the client — the analyzer result
 * model with python PgCopyWithModel field names, possibly edited by the user.
 */
public class DmpCsvImportSettings {

    private final Map<String, Object> map;

    public DmpCsvImportSettings(Map<String, Object> map) {
        this.map = map == null ? Map.of() : map;
    }

    private String str(String key) {
        Object value = map.get(key);
        if (value == null) {
            return null;
        }
        String s = String.valueOf(value);
        return s.isEmpty() ? null : s;
    }

    public String getDelimiter() {
        return str("delimiter");
    }

    public String getQuote() {
        return str("quote");
    }

    public String getEscape() {
        return str("escape");
    }

    public String getNullString() {
        Object value = map.get("null");
        return value == null ? null : String.valueOf(value);
    }

    public boolean hasHeader() {
        Object value = map.get("header");
        if (value instanceof Boolean b) {
            return b;
        }
        // python allows the literal "match" which also implies a header row
        return value != null && !"false".equalsIgnoreCase(String.valueOf(value));
    }

    public String getFileEncoding() {
        return str("file_encoding");
    }

    public String getDatestyle() {
        return str("datestyle");
    }

    public String getIntervalstyle() {
        return str("intervalstyle");
    }

    @SuppressWarnings("unchecked")
    public Map<String, String> getColumns() {
        Object value = map.get("columns");
        if (!(value instanceof Map)) {
            return new LinkedHashMap<>();
        }
        Map<String, String> columns = new LinkedHashMap<>();
        for (Map.Entry<Object, Object> e : ((Map<Object, Object>) value).entrySet()) {
            columns.put(String.valueOf(e.getKey()), String.valueOf(e.getValue()));
        }
        return columns;
    }

    /**
     * python codec name -> postgres COPY ENCODING name.
     */
    public String getPostgresEncoding() {
        String encoding = getFileEncoding();
        if (encoding == null) {
            return null;
        }
        return switch (encoding.toLowerCase(Locale.ROOT)) {
            case "utf-8", "utf8", "utf-8-sig" -> "UTF8";
            case "cp1251", "windows-1251" -> "WIN1251";
            case "cp1252", "windows-1252" -> "WIN1252";
            case "latin-1", "latin1", "iso-8859-1" -> "LATIN1";
            case "cp866" -> "WIN866";
            case "koi8-r" -> "KOI8R";
            default -> null;
        };
    }

    public boolean isUtf8Sig() {
        String encoding = getFileEncoding();
        return encoding != null && encoding.toLowerCase(Locale.ROOT).equals("utf-8-sig");
    }
}
