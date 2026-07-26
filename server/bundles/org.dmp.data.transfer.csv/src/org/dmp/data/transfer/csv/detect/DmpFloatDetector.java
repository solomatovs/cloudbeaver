/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv.detect;

import org.dmp.data.transfer.csv.DmpPgCopyWithModel;

import java.util.regex.Pattern;

/**
 * Port of FloatDetector / FloatTypeSetting / FloatDetectorStat / FloatType.
 */
public class DmpFloatDetector extends DmpAbstractDetector {

    public static class Setting extends DmpTypeSetting {
        // "real" | "double precision"
        public String minCapacity;
    }

    public static class Stat extends DmpDetectorStat {
        public Double minValue;
        public Double maxValue;
        public int maxFractional;

        @Override
        public void resetStat() {
            super.resetStat();
            minValue = null;
            maxValue = null;
            maxFractional = 0;
        }

        @Override
        public String printStat(boolean dataDebug) {
            return "min_value: " + minValue + ", max_value: " + maxValue
                + ", max_fractional: " + maxFractional + ", " + super.printStat(dataDebug);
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

        /**
         * Port of FloatType.pg_type_for_float: pack to float32 and compare.
         */
        public static String pgTypeForFloat(double value) {
            if ((double) (float) value == value) {
                return "real";
            }
            return "double precision";
        }

        public String getType() {
            double maxValue = Math.abs(stat.maxValue != null ? stat.maxValue : 0);
            double minValue = Math.abs(stat.minValue != null ? stat.minValue : 0);
            double statValue = Math.max(minValue, maxValue);

            String statType = pgTypeForFloat(statValue);

            String baseType;
            if (setting.minCapacity != null) {
                if ("double precision".equals(setting.minCapacity) || "double precision".equals(statType)) {
                    baseType = "double precision";
                } else {
                    baseType = "real";
                }
            } else {
                baseType = statType;
            }
            return wrapNullable(setting, stat, baseType);
        }

        @Override
        public String toString() {
            return name + " " + getType() + " (" + stat.printStat(setting.dataDebug) + ")";
        }
    }

    private static final Pattern PATTERN = Pattern.compile("^[+-]?(?:\\d+\\.\\d*|\\.\\d+|\\d+)([eE][+-]?\\d+)?$");

    private final Setting setting;
    private final Stat stat;

    public DmpFloatDetector(Setting setting) {
        super(setting, new Stat());
        this.setting = setting;
        this.stat = (Stat) baseStat;
    }

    private int getFractional(String valueStr) {
        int fractional = 0;
        int dot = valueStr.lastIndexOf('.');
        if (dot >= 0) {
            String tail = valueStr.substring(dot + 1);
            // python: len(value_str.split(".")[-1].rstrip("Z"))
            int end = tail.length();
            while (end > 0 && tail.charAt(end - 1) == 'Z') {
                end--;
            }
            fractional = end;
        }
        return fractional;
    }

    private void updateStats(double value, String valueStr) {
        stat.maxValue = stat.maxValue != null ? Math.max(stat.maxValue, value) : value;
        stat.minValue = stat.minValue != null ? Math.min(stat.minValue, value) : value;
        stat.maxFractional = Math.max(stat.maxFractional, getFractional(valueStr));
    }

    @Override
    public void analyzeValue(String value) {
        stat.totalCount++;
        if (value == null) {
            stat.noneCount++;
            return;
        }
        stat.values.add(value);

        if (PATTERN.matcher(value.strip()).matches()) {
            try {
                double parsed = Double.parseDouble(value.strip());
                updateStats(parsed, value);
                stat.detectCount++;
            } catch (NumberFormatException e) {
                // not a float
            }
        }
    }

    @Override
    public DmpColumnType selectBestType(String name) {
        return new Type(name, setting, stat);
    }
}
