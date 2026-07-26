/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv;

/**
 * Analyzer failure (python raises ValueError with the same messages).
 */
public class DmpCsvAnalyzeException extends Exception {

    public DmpCsvAnalyzeException(String message) {
        super(message);
    }

    public DmpCsvAnalyzeException(String message, Throwable cause) {
        super(message, cause);
    }
}
