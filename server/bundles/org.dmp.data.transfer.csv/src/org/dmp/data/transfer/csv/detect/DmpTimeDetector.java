/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv.detect;

import org.dmp.data.transfer.csv.DmpPgCopyWithModel;

import java.util.regex.Pattern;

/**
 * Port of TimeDetector / TimeTypeSetting / TimeDetectorStat / TimeType.
 */
public class DmpTimeDetector extends DmpAbstractDetector {

    public static class Setting extends DmpTypeSetting {
        public Integer minPrecision = 0;
    }

    public static class Stat extends DmpDetectorStat {
        public int maxPrecision;

        @Override
        public void resetStat() {
            super.resetStat();
            maxPrecision = 0;
        }

        @Override
        public String printStat(boolean dataDebug) {
            return "max_precision: " + maxPrecision + ", " + super.printStat(dataDebug);
        }
    }

    public static class Type implements DmpColumnType {
        private final String name;
        private final Setting setting;
        private final Stat stat;

        public Type(String name, Setting setting, Stat stat) {
            this.name = name;
            this.setting = setting;
            this.stat = stat;
        }

        @Override
        public void save(DmpPgCopyWithModel model) {
            model.columns().put(name, getType());
        }

        public String getType() {
            int statPrecision = stat.maxPrecision;
            if (setting.minPrecision != null && setting.minPrecision > statPrecision) {
                statPrecision = setting.minPrecision;
            }
            return wrapNullable(setting, stat, "time(" + statPrecision + ")");
        }

        @Override
        public String toString() {
            return name + " " + getType() + " (" + stat.printStat(setting.dataDebug) + ")";
        }
    }

    private static final Pattern[] PATTERNS = {
        // HH:MM:SS with optional microseconds
        Pattern.compile("^(?:[01]\\d|2[0-3]):[0-5]\\d:[0-5]\\d(?:\\.\\d{1,6})?$"),
        // HH:MM
        Pattern.compile("^(?:[01]\\d|2[0-3]):[0-5]\\d$"),
    };

    private final Setting setting;
    private final Stat stat;

    public DmpTimeDetector(Setting setting) {
        super(setting, new Stat());
        this.setting = setting;
        this.stat = (Stat) baseStat;
    }

    private void updateMicroseconds(String value) {
        Integer curMaxPrecision = extractMicroseconds(value);
        if (curMaxPrecision != null) {
            stat.maxPrecision = Math.max(stat.maxPrecision, curMaxPrecision);
        }
    }

    @Override
    public void analyzeValue(String value) {
        stat.totalCount++;
        if (value == null) {
            stat.noneCount++;
            return;
        }
        stat.values.add(value);

        boolean isPlus = false;
        for (Pattern pattern : PATTERNS) {
            if (pattern.matcher(value.strip()).matches()) {
                updateMicroseconds(value);
                if (!isPlus) {
                    stat.detectCount++;
                    isPlus = true;
                }
            }
        }
    }

    @Override
    public DmpColumnType selectBestType(String name) {
        return new Type(name, setting, stat);
    }
}
