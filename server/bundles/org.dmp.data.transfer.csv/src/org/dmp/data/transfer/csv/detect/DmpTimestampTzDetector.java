/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv.detect;

import org.dmp.data.transfer.csv.DmpPgCopyWithModel;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Port of TimestampTzDetector / TimestampTzSetting / TimestampTzDetectorStat / TimestampTzType.
 */
public class DmpTimestampTzDetector extends DmpAbstractDetector {

    public static class Setting extends DmpTypeSetting {
        public String style;
        public Integer minPrecision;
    }

    public static class Stat extends DmpDetectorStat {
        public Map<String, Integer> style = new LinkedHashMap<>();
        public int maxPrecision;

        @Override
        public void resetStat() {
            super.resetStat();
            style = new LinkedHashMap<>();
            maxPrecision = 0;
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
            model.setDatestyle(getDatestyle());
        }

        public String getType() {
            int precision = stat.maxPrecision;
            if (setting.minPrecision != null && setting.minPrecision > precision) {
                precision = setting.minPrecision;
            }
            return wrapNullable(setting, stat, "timestamptz(" + precision + ")");
        }

        public String getDatestyle() {
            if (setting.style != null) {
                return setting.style;
            }
            return DmpDateDetector.maxCountKey(stat.style);
        }

        @Override
        public String toString() {
            return name + " " + getType() + " (" + stat.printStat(setting.dataDebug) + ")";
        }
    }

    private static final Object[][] PATTERNS = {
        // ISO with timezone
        {Pattern.compile("^\\d{4}[-/]\\d{1,2}[-/]\\d{1,2}[T ]\\d{1,2}:\\d{2}:\\d{2}(?:\\.\\d{1,6})?(?:Z|[+-]\\d{2}:?\\d{2})$"), "ISO"},
        // European with timezone
        {Pattern.compile("^\\d{1,2}[./\\-]\\d{1,2}[./\\-]\\d{4}[T ]\\d{1,2}:\\d{2}:\\d{2}(?:\\.\\d{1,6})?(?:Z|[+-]\\d{2}:?\\d{2})$"), "European"},
        // US with timezone
        {Pattern.compile("^\\d{1,2}[/\\-]\\d{1,2}[/\\-]\\d{4}[T ]\\d{1,2}:\\d{2}:\\d{2}(?:\\.\\d{1,6})?(?:Z|[+-]\\d{2}:?\\d{2})$"), "US"},
        // RFC formats and others
        {Pattern.compile("^\\d{4}[-/]\\d{1,2}[-/]\\d{1,2}[T ]\\d{1,2}:\\d{2}:\\d{2}(?:\\.\\d+)?[+-]\\d{1,2}$"), "ISO"},
    };

    private final Setting setting;
    private final Stat stat;

    public DmpTimestampTzDetector(Setting setting) {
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
        for (Object[] entry : PATTERNS) {
            Pattern pattern = (Pattern) entry[0];
            String style = (String) entry[1];
            if (pattern.matcher(value.strip()).matches()) {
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
