/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv;

/**
 * Port of the CsvAnalyzerSetting.dialect preference dict: nullable overrides
 * applied on top of the sniffed dialect (CSVAnalyzer._dialect_apply) or used
 * to build a dialect from scratch (Helper.dict_to_dialect defaults).
 */
public class DmpDialectOverride {

    public Character delimiter;
    public Character quoteChar;
    public Character escapeChar;
    public Boolean doubleQuote;
    public Boolean skipInitialSpace;
    public String lineTerminator;
    public DmpCsvQuoting quoting;

    public boolean isEmpty() {
        return delimiter == null && quoteChar == null && escapeChar == null
            && doubleQuote == null && skipInitialSpace == null
            && lineTerminator == null && quoting == null;
    }

    /**
     * Port of Helper.dict_to_dialect: overrides on top of the default dialect.
     */
    public DmpCsvDialect toDialect() {
        DmpCsvDialect dialect = new DmpCsvDialect();
        applyTo(dialect);
        return dialect;
    }

    /**
     * Port of CSVAnalyzer._dialect_apply.
     */
    public void applyTo(DmpCsvDialect dialect) {
        if (delimiter != null) {
            dialect.setDelimiter(delimiter);
        }
        if (quoteChar != null) {
            dialect.setQuoteChar(quoteChar);
        }
        if (escapeChar != null) {
            dialect.setEscapeChar(escapeChar);
        }
        if (doubleQuote != null) {
            dialect.setDoubleQuote(doubleQuote);
        }
        if (skipInitialSpace != null) {
            dialect.setSkipInitialSpace(skipInitialSpace);
        }
        if (lineTerminator != null) {
            dialect.setLineTerminator(lineTerminator);
        }
        if (quoting != null) {
            dialect.setQuoting(quoting);
        }
    }
}
