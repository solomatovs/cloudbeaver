/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv;

/**
 * Port of python csv.QUOTE_* constants.
 */
public enum DmpCsvQuoting {
    MINIMAL(0),
    ALL(1),
    NONNUMERIC(2),
    NONE(3);

    private final int code;

    DmpCsvQuoting(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static DmpCsvQuoting fromCode(int code) {
        for (DmpCsvQuoting value : values()) {
            if (value.code == code) {
                return value;
            }
        }
        return MINIMAL;
    }
}
