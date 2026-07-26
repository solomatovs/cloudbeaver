/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv.detect;

import org.dmp.data.transfer.csv.DmpPgCopyWithModel;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Port of IntervalDetector / IntervalTypeSetting / IntervalDetectorStat / IntervalType.
 */
public class DmpIntervalDetector extends DmpAbstractDetector {

    public static class Setting extends DmpTypeSetting {
        public String style;
        public Integer minPrecision = 0;
    }

    public static class Stat extends DmpDetectorStat {
        public Map<String, Integer> style = new LinkedHashMap<>();
        public int maxPrecision;

        @Override
        public void resetStat() {
            super.resetStat();
            maxPrecision = 0;
            style = new LinkedHashMap<>();
        }

        @Override
        public String printStat(boolean dataDebug) {
            return "style: " + style + ", max_precision: " + maxPrecision + ", " + super.printStat(dataDebug);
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
            model.setIntervalstyle(getIntervalStyle());
        }

        public String getIntervalStyle() {
            if (setting.style != null) {
                return setting.style;
            }
            return DmpDateDetector.maxCountKey(stat.style);
        }

        public String getType() {
            int statPrecision = stat.maxPrecision;
            if (setting.minPrecision != null && setting.minPrecision > statPrecision) {
                statPrecision = setting.minPrecision;
            }
            if (statPrecision > 0) {
                return wrapNullable(setting, stat, "interval(" + statPrecision + ")");
            }
            return wrapNullable(setting, stat, "interval");
        }

        @Override
        public String toString() {
            return name + " " + getType() + " (" + stat.printStat(setting.dataDebug) + ")";
        }
    }

    // same styles and order as the python patterns dict
    private static final Object[][] PATTERNS = {
        {"postgres", Pattern.compile(
            "^\\d+\\s+years?|\\d+\\s+mons?|\\d+\\s+days?|\\d{1,2}:\\d{2}(:\\d{2}(?:\\.\\d{1,6})?)?$",
            Pattern.CASE_INSENSITIVE)},
        {"postgres_verbose", Pattern.compile(
            "^@\\s.*(years?|mons?|days?|hours?|mins?|secs?)$",
            Pattern.CASE_INSENSITIVE)},
        {"sql_standard", Pattern.compile(
            "^P(?:\\d+Y)?(?:\\d+M)?(?:\\d+D)?(?:T(?:\\d+H)?(?:\\d+M)?(?:\\d+(?:\\.\\d+)?S)?)?$",
            Pattern.CASE_INSENSITIVE)},
        {"iso_8601", Pattern.compile(
            "^P(?:\\d+W|(?:\\d+Y)?(?:\\d+M)?(?:\\d+D)?(?:T(?:\\d+H)?(?:\\d+M)?(?:\\d+(?:\\.\\d+)?S)?)?)$",
            Pattern.CASE_INSENSITIVE)},
    };

    private final Setting setting;
    private final Stat stat;

    public DmpIntervalDetector(Setting setting) {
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
        // NB: python IntervalDetector.analyze_value does not append to stat.values

        boolean isPlus = false;
        for (Object[] entry : PATTERNS) {
            String style = (String) entry[0];
            Pattern pattern = (Pattern) entry[1];
            // python re.match anchors at the start only -> lookingAt
            if (pattern.matcher(value.strip()).lookingAt()) {
                stat.style.merge(style, 1, Integer::sum);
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
