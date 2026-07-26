/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Port of python csv.Dialect (mutable holder, as the analyzer overrides
 * sniffed values with user preferences — CSVAnalyzer._dialect_apply).
 * Defaults match Helper.dict_to_dialect / csv.excel.
 */
public class DmpCsvDialect {

    private char delimiter = ',';
    private Character quoteChar = '"';
    private Character escapeChar = null;
    private boolean doubleQuote = true;
    private boolean skipInitialSpace = false;
    private String lineTerminator = "\r\n";
    private DmpCsvQuoting quoting = DmpCsvQuoting.MINIMAL;

    public char getDelimiter() {
        return delimiter;
    }

    public void setDelimiter(char delimiter) {
        this.delimiter = delimiter;
    }

    public Character getQuoteChar() {
        return quoteChar;
    }

    public void setQuoteChar(Character quoteChar) {
        this.quoteChar = quoteChar;
    }

    public Character getEscapeChar() {
        return escapeChar;
    }

    public void setEscapeChar(Character escapeChar) {
        this.escapeChar = escapeChar;
    }

    public boolean isDoubleQuote() {
        return doubleQuote;
    }

    public void setDoubleQuote(boolean doubleQuote) {
        this.doubleQuote = doubleQuote;
    }

    public boolean isSkipInitialSpace() {
        return skipInitialSpace;
    }

    public void setSkipInitialSpace(boolean skipInitialSpace) {
        this.skipInitialSpace = skipInitialSpace;
    }

    public String getLineTerminator() {
        return lineTerminator;
    }

    public void setLineTerminator(String lineTerminator) {
        this.lineTerminator = lineTerminator;
    }

    public DmpCsvQuoting getQuoting() {
        return quoting;
    }

    public void setQuoting(DmpCsvQuoting quoting) {
        this.quoting = quoting;
    }

    /**
     * Port of Helper.dialect_to_dict.
     */
    public Map<String, Object> toMap() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("delimiter", String.valueOf(delimiter));
        result.put("quotechar", quoteChar == null ? null : String.valueOf(quoteChar));
        result.put("escapechar", escapeChar == null ? null : String.valueOf(escapeChar));
        result.put("doublequote", doubleQuote);
        result.put("skipinitialspace", skipInitialSpace);
        result.put("lineterminator", lineTerminator);
        result.put("quoting", quoting.getCode());
        return result;
    }
}
