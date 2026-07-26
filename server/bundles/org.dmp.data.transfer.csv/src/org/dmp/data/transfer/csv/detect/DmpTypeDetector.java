/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv.detect;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Port of TypeDetector.
 */
public class DmpTypeDetector {

    private final DmpDetectorStat stat = new DmpDetectorStat();
    private final List<DmpAbstractDetector> detectors;

    public DmpTypeDetector(List<DmpAbstractDetector> detectors) {
        this.detectors = detectors;
    }

    public void resetStat() {
        stat.resetStat();
    }

    /**
     * Port of analyze_column.
     */
    public void analyzeColumn(List<String> values) {
        resetStat();
        for (DmpAbstractDetector detector : detectors) {
            detector.resetStat();
        }

        for (String value : values) {
            stat.totalCount++;
            if (value == null) {
                stat.noneCount++;
            }
            stat.values.add(value);

            for (DmpAbstractDetector detector : detectors) {
                detector.analyzeValue(value);
            }

            int max = 0;
            for (DmpAbstractDetector detector : detectors) {
                max = Math.max(max, detector.getDetectCount());
            }
            stat.detectCount = max;
        }
    }

    /**
     * Port of select_best_type.
     */
    public DmpColumnType selectBestType(String colName) {
        int totalValue = stat.totalCount;
        int totalValueNone = stat.noneCount;

        if (totalValue == 0) {
            return new DmpUnknownType(colName);
        }
        if (totalValue == totalValueNone) {
            return new DmpUnknownType(colName);
        }

        List<DmpAbstractDetector> sorted = new ArrayList<>(detectors);
        sorted.sort(Comparator.comparingInt(DmpAbstractDetector::getPriority));
        for (DmpAbstractDetector detector : sorted) {
            if (!detector.isEnable()) {
                continue;
            }
            if (detector.hasCoverageThreshold()) {
                return detector.selectBestType(colName);
            }
        }

        return new DmpUnknownType(colName);
    }
}
