/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv.detect;

/**
 * Port of AbstractDetector.
 */
public abstract class DmpAbstractDetector {

    protected final DmpTypeSetting baseSetting;
    protected final DmpDetectorStat baseStat;

    protected DmpAbstractDetector(DmpTypeSetting setting, DmpDetectorStat stat) {
        this.baseSetting = setting;
        this.baseStat = stat;
    }

    /**
     * Port of analyze_value — collects every possible interpretation of the value.
     */
    public abstract void analyzeValue(String value);

    /**
     * Port of select_best_type.
     */
    public abstract DmpColumnType selectBestType(String name);

    public void resetStat() {
        baseStat.resetStat();
    }

    public boolean isEnable() {
        return baseSetting.enable;
    }

    public int getPriority() {
        return baseSetting.priority;
    }

    /**
     * Port of has_coverage_threshold.
     */
    public boolean hasCoverageThreshold() {
        if (baseSetting.minCoverageThreshold != null) {
            return baseStat.getCovered() >= baseSetting.minCoverageThreshold;
        }
        return true;
    }

    public int getDetectCount() {
        return baseStat.detectCount;
    }

    private static final java.util.regex.Pattern FRACTIONAL_SECONDS = java.util.regex.Pattern.compile("\\.(\\d+)");

    /**
     * Port of extract_microseconds — number of fractional second digits or null.
     */
    protected static Integer extractMicroseconds(String value) {
        java.util.regex.Matcher m = FRACTIONAL_SECONDS.matcher(value);
        if (m.find()) {
            return m.group(1).length();
        }
        return null;
    }

    /**
     * Port of _wrap_nullable.
     */
    protected static String wrapNullable(DmpTypeSetting setting, DmpDetectorStat stat, String value) {
        if (setting.nullOnly != null && setting.nullOnly) {
            return value + " null";
        }
        if (stat.noneCount != 0) {
            return value + " null";
        }
        return value + " not null";
    }
}
