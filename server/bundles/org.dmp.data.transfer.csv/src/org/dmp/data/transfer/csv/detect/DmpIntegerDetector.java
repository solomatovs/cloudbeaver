/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv.detect;

import org.dmp.data.transfer.csv.DmpPgCopyWithModel;

import java.math.BigInteger;
import java.util.regex.Pattern;

/**
 * Port of IntegerDetector / IntegerTypeSetting / IntegerDetectorStat /
 * IntegerType / IntegerCapacity.
 */
public class DmpIntegerDetector extends DmpAbstractDetector {

    public static final long SMALLINT_CAPACITY = 32767L;
    public static final long INTEGER_CAPACITY = 2147483647L;
    public static final long BIGINT_CAPACITY = 9223372036854775807L;

    public static class Setting extends DmpTypeSetting {
        // "smallint" | "integer" | "bigint"
        public String minCapacity;
    }

    public static class Stat extends DmpDetectorStat {
        public Long minValue;
        public Long maxValue;

        @Override
        public void resetStat() {
            super.resetStat();
            minValue = null;
            maxValue = null;
        }

        @Override
        public String printStat(boolean dataDebug) {
            return "min_value: " + minValue + ", max_value: " + maxValue + ", " + super.printStat(dataDebug);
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
            long maxValue = Math.abs(stat.maxValue != null ? stat.maxValue : 0);
            long minValue = Math.abs(stat.minValue != null ? stat.minValue : 0);
            long statValue = Math.max(minValue, maxValue);

            long capacity;
            if (setting.minCapacity != null) {
                long named = switch (setting.minCapacity) {
                    case "smallint" -> SMALLINT_CAPACITY;
                    case "bigint" -> BIGINT_CAPACITY;
                    default -> INTEGER_CAPACITY;
                };
                capacity = Math.max(named, statValue);
            } else {
                capacity = statValue;
            }

            String baseType;
            if (capacity >= 0 && capacity <= SMALLINT_CAPACITY) {
                baseType = "smallint";
            } else if (capacity <= INTEGER_CAPACITY) {
                baseType = "integer";
            } else if (capacity <= BIGINT_CAPACITY) {
                baseType = "bigint";
            } else {
                baseType = "integer";
            }
            return wrapNullable(setting, stat, baseType);
        }

        @Override
        public String toString() {
            return name + " " + getType() + " (" + stat.printStat(setting.dataDebug) + ")";
        }
    }

    private static final Pattern PATTERN = Pattern.compile("^[+-]?\\d+$");

    private final Setting setting;
    private final Stat stat;

    public DmpIntegerDetector(Setting setting) {
        super(setting, new Stat());
        this.setting = setting;
        this.stat = (Stat) baseStat;
    }

    private void updateStats(long value) {
        stat.maxValue = stat.maxValue != null ? Math.max(stat.maxValue, value) : value;
        stat.minValue = stat.minValue != null ? Math.min(stat.minValue, value) : value;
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
            // python parses an unbounded int and rejects values over bigint capacity
            BigInteger integer;
            try {
                integer = new BigInteger(value.strip());
            } catch (NumberFormatException e) {
                return;
            }
            if (integer.abs().compareTo(BigInteger.valueOf(BIGINT_CAPACITY)) > 0) {
                // overflow integer value
                return;
            }
            updateStats(integer.longValueExact());
            stat.detectCount++;
        }
    }

    @Override
    public DmpColumnType selectBestType(String name) {
        return new Type(name, setting, stat);
    }
}
