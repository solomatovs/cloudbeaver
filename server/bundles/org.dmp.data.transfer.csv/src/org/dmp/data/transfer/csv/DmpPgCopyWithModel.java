/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Port of PgCopyWithModel — the parameter model for a postgres COPY ... WITH
 * statement produced by the analyzer. Map keys in {@link #toMap()} keep the
 * python field names so that merged manual settings stay compatible.
 */
public class DmpPgCopyWithModel {

    private Map<String, String> columns;
    private Boolean freeze;
    private String delimiter;
    private String nullValue;
    private String defaultValue;
    // Boolean or the literal "match" (python: Optional[bool | Literal["match"]])
    private Object header;
    private String quote;
    private String escape;
    // list of column names or the literal "*"
    private Object forceQuote;
    private Object forceNotNull;
    private Object forceNull;
    private String onError;
    private String fileEncoding;
    private String clientEncoding;
    private String logVerbosity;
    private String datestyle;
    private String intervalstyle;
    private String timezone;
    private String extraFloatDigits;
    private String lcMonetary;
    private String lcNumeric;
    private String lcTime;

    public Map<String, String> getColumns() {
        return columns;
    }

    public void setColumns(Map<String, String> columns) {
        this.columns = columns;
    }

    /**
     * Port of TypeInterface.save() helpers: lazily creates the columns map.
     */
    public Map<String, String> columns() {
        if (columns == null) {
            columns = new LinkedHashMap<>();
        }
        return columns;
    }

    public void loadEncoding(String encoding) {
        this.fileEncoding = encoding;
    }

    /**
     * Port of PgCopyWithModel.load_dialect.
     */
    public void loadDialect(DmpCsvDialect dialect) {
        if (dialect == null) {
            return;
        }
        this.delimiter = String.valueOf(dialect.getDelimiter());
        if (dialect.getQuoteChar() != null) {
            this.quote = String.valueOf(dialect.getQuoteChar());
        }
        if (dialect.getEscapeChar() != null) {
            this.escape = String.valueOf(dialect.getEscapeChar());
        }
        if (dialect.getQuoting() == DmpCsvQuoting.ALL) {
            this.forceQuote = "*";
        } else if (dialect.getQuoting() == DmpCsvQuoting.NONE) {
            this.quote = null;
            if (dialect.getEscapeChar() != null) {
                this.escape = String.valueOf(dialect.getEscapeChar());
            }
        }
    }

    public void loadHasHeader(Boolean hasHeader) {
        if (hasHeader != null) {
            this.header = hasHeader;
        }
    }

    public String getDelimiter() {
        return delimiter;
    }

    public void setDelimiter(String delimiter) {
        this.delimiter = delimiter;
    }

    public String getNullValue() {
        return nullValue;
    }

    public void setNullValue(String nullValue) {
        this.nullValue = nullValue;
    }

    public Object getHeader() {
        return header;
    }

    public void setHeader(Object header) {
        this.header = header;
    }

    public String getQuote() {
        return quote;
    }

    public void setQuote(String quote) {
        this.quote = quote;
    }

    public String getEscape() {
        return escape;
    }

    public void setEscape(String escape) {
        this.escape = escape;
    }

    public String getFileEncoding() {
        return fileEncoding;
    }

    public void setFileEncoding(String fileEncoding) {
        this.fileEncoding = fileEncoding;
    }

    public String getDatestyle() {
        return datestyle;
    }

    public void setDatestyle(String datestyle) {
        this.datestyle = datestyle;
    }

    public String getIntervalstyle() {
        return intervalstyle;
    }

    public void setIntervalstyle(String intervalstyle) {
        this.intervalstyle = intervalstyle;
    }

    /**
     * Port of PgCopyWithModel.to_dict (python field names preserved).
     */
    public Map<String, Object> toMap() {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("columns", columns);
        res.put("freeze", freeze);
        res.put("delimiter", delimiter);
        res.put("null", nullValue);
        res.put("default", defaultValue);
        res.put("header", header);
        res.put("quote", quote);
        res.put("escape", escape);
        res.put("force_quote", forceQuote);
        res.put("force_not_null", forceNotNull);
        res.put("force_null", forceNull);
        res.put("on_error", onError);
        res.put("file_encoding", fileEncoding);
        res.put("client_encoding", clientEncoding);
        res.put("log_verbosity", logVerbosity);
        res.put("datestyle", datestyle);
        res.put("intervalstyle", intervalstyle);
        res.put("timezone", timezone);
        res.put("extra_float_digits", extraFloatDigits);
        res.put("lc_monetary", lcMonetary);
        res.put("lc_numeric", lcNumeric);
        res.put("lc_time", lcTime);
        return res;
    }
}
