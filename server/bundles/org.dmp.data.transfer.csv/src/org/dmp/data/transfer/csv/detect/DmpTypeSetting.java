/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv.detect;

/**
 * Port of AbstractTypeSetting.
 */
public class DmpTypeSetting {

    public boolean enable = true;
    public int priority = 1;
    public Double minCoverageThreshold;
    public Boolean nullOnly;
    public boolean dataDebug = false;
}
