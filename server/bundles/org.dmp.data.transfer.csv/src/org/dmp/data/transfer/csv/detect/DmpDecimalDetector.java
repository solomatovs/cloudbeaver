/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv.detect;

import org.dmp.data.transfer.csv.DmpPgCopyWithModel;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/**
 * Port of DecimalDetector / DecimalTypeSetting / DecimalDetectorStat / DecimalType.
 */
public class DmpDecimalDetector extends DmpAbstractDetector {

    public static class Setting extends DmpTypeSetting {
        public Integer minIntDigits;
        public Integer minScale;
    }

    public static class Stat extends DmpDetectorStat {
        public BigDecimal minValue;
        public BigDecimal maxValue;
        public int maxScale;
        public int maxIntDigits;

        @Override
        public void resetStat() {
            super.resetStat();
            minValue = null;
            maxValue = null;
            maxScale = 0;
            maxIntDigits = 0;
        }

        @Override
        public String printStat(boolean dataDebug) {
            return "min_value: " + minValue + ", max_value: " + maxValue
                + ", max_int_digits: " + maxIntDigits + ", max_scale: " + maxScale
                + ", " + super.printStat(dataDebug);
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
            int scale = stat.maxScale;
            int intDigits = stat.maxIntDigits;

            if (setting.minIntDigits != null && setting.minIntDigits > intDigits) {
                intDigits = setting.minIntDigits;
            }
            if (setting.minScale != null && setting.minScale > scale) {
                scale = setting.minScale;
            }

            int precision = intDigits + scale;
            String baseType = "decimal(" + precision + ", " + scale + ")";
            return wrapNullable(setting, stat, baseType);
        }

        @Override
        public String toString() {
            return name + " " + getType() + " (" + stat.printStat(setting.dataDebug) + ")";
        }
    }

    private static final Pattern PATTERN = Pattern.compile("^[+-]?\\d+(\\.\\d+)?$");

    private final Setting setting;
    private final Stat stat;

    public DmpDecimalDetector(Setting setting) {
        super(setting, new Stat());
        this.setting = setting;
        this.stat = (Stat) baseStat;
    }

    /**
     * Port of get_precision_scale_parts (Decimal.as_tuple semantics).
     */
    private void updateStats(BigDecimal value) {
        stat.maxValue = stat.maxValue != null ? stat.maxValue.max(value) : value;
        stat.minValue = stat.minValue != null ? stat.minValue.min(value) : value;

        int digits = value.precision();
        int scale = Math.max(value.scale(), 0);
        int intDigits = digits >= scale ? digits - scale : 0;

        stat.maxScale = Math.max(stat.maxScale, scale);
        stat.maxIntDigits = Math.max(stat.maxIntDigits, intDigits);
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
                updateStats(new BigDecimal(value.strip()));
                stat.detectCount++;
            } catch (NumberFormatException e) {
                // not a decimal
            }
        }
    }

    @Override
    public DmpColumnType selectBestType(String name) {
        return new Type(name, setting, stat);
    }
}
