/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv;

/**
 * Port of csv.Error raised by the CPython reader.
 */
public class DmpCsvReaderException extends RuntimeException {

    public DmpCsvReaderException(String message) {
        super(message);
    }
}
