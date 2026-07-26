/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv.detect;

import org.dmp.data.transfer.csv.DmpPgCopyWithModel;

/**
 * Port of VarcharDetector / VarcharTypeSetting / VarcharDetectorStat / VarcharType.
 */
public class DmpVarcharDetector extends DmpAbstractDetector {

    public static class Setting extends DmpTypeSetting {
        public Integer minPrecision;
    }

    public static class Stat extends DmpDetectorStat {
        public Integer minLength;
        public Integer maxLength;

        @Override
        public void resetStat() {
            super.resetStat();
            minLength = null;
            maxLength = null;
        }

        @Override
        public String printStat(boolean dataDebug) {
            return "min_length: " + minLength + ", max_length: " + maxLength + ", " + super.printStat(dataDebug);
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
            String baseType = "varchar";
            if (stat.maxLength != null && stat.maxLength > 0) {
                int length;
                if (setting.minPrecision != null) {
                    length = Math.max(setting.minPrecision, stat.maxLength);
                } else {
                    length = stat.maxLength;
                }
                baseType = baseType + "(" + length + ")";
            } else if (setting.minPrecision != null) {
                baseType = baseType + "(" + setting.minPrecision + ")";
            }
            return wrapNullable(setting, stat, baseType);
        }

        @Override
        public String toString() {
            return name + " " + getType() + " (" + stat.printStat(setting.dataDebug) + ")";
        }
    }

    private final Setting setting;
    private final Stat stat;

    public DmpVarcharDetector(Setting setting) {
        super(setting, new Stat());
        this.setting = setting;
        this.stat = (Stat) baseStat;
    }

    private void updateStats(String value) {
        int length = value.length();
        stat.maxLength = stat.maxLength != null ? Math.max(stat.maxLength, length) : length;
        stat.minLength = stat.minLength != null ? Math.min(stat.minLength, length) : length;
    }

    @Override
    public void analyzeValue(String value) {
        stat.totalCount++;
        if (value == null) {
            stat.noneCount++;
            return;
        }
        stat.values.add(value);
        updateStats(value);
        stat.detectCount++;
    }

    @Override
    public DmpColumnType selectBestType(String name) {
        return new Type(name, setting, stat);
    }
}
