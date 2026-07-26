/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv;

/**
 * Port of HeaderDetectSetting.
 */
public class DmpHeaderDetectSetting {

    public Boolean firstRow;
    public Boolean strip;
    public Boolean translit;
    public Boolean snakeCase;
}
