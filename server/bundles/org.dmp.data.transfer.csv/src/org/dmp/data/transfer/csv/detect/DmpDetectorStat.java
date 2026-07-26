/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv.detect;

import java.util.ArrayList;
import java.util.List;

/**
 * Port of AbstractDetectorStat.
 */
public class DmpDetectorStat {

    public int totalCount;
    public int detectCount;
    public int noneCount;
    public List<String> values = new ArrayList<>();

    public double getCovered() {
        int notNone = totalCount - noneCount;
        if (notNone == 0) {
            return 0;
        }
        return (double) detectCount / notNone;
    }

    public void resetStat() {
        totalCount = 0;
        detectCount = 0;
        noneCount = 0;
        values = new ArrayList<>();
    }

    public String printStat(boolean dataDebug) {
        StringBuilder sb = new StringBuilder();
        sb.append("total_count: ").append(totalCount)
            .append(", detect_count: ").append(detectCount)
            .append(", none_count: ").append(noneCount);
        if (dataDebug) {
            sb.append("\nsample data:\n");
            for (String value : values) {
                sb.append('\t').append(value).append('\n');
            }
        }
        return sb.toString();
    }
}
