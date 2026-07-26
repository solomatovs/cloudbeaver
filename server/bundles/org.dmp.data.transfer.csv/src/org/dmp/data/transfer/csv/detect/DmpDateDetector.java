/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv.detect;

import org.dmp.data.transfer.csv.DmpPgCopyWithModel;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Port of DateDetector / DateTypeSetting / DateDetectorStat / DateType.
 */
public class DmpDateDetector extends DmpAbstractDetector {

    public static class Setting extends DmpTypeSetting {
        public String style;
    }

    public static class Stat extends DmpDetectorStat {
        public Map<String, Integer> style = new LinkedHashMap<>();

        @Override
        public void resetStat() {
            super.resetStat();
            style = new LinkedHashMap<>();
        }

        @Override
        public String printStat(boolean dataDebug) {
            return "style: " + style + ", " + super.printStat(dataDebug);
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
            return wrapNullable(setting, stat, "date");
        }

        public String getDatestyle() {
            if (setting.style != null) {
                return setting.style;
            }
            // python: max({}.items()) would raise on an empty dict — here empty -> null
            return maxCountKey(stat.style);
        }

        @Override
        public String toString() {
            return name + " " + getType() + " (" + stat.printStat(setting.dataDebug) + ")";
        }
    }

    static String maxCountKey(Map<String, Integer> counts) {
        String best = null;
        int bestCount = Integer.MIN_VALUE;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (e.getValue() > bestCount) {
                best = e.getKey();
                bestCount = e.getValue();
            }
        }
        return best;
    }

    // same order and styles as the python pattern list
    private static final Object[][] PATTERNS = {
        // ISO date formats (YYYY-MM-DD, YYYY/MM/DD)
        {Pattern.compile("^\\d{4}[-/]\\d{1,2}[-/]\\d{1,2}$"), "ISO"},
        // US date formats (MM/DD/YYYY, MM-DD-YYYY)
        {Pattern.compile("^\\d{1,2}[/\\-]\\d{1,2}[/\\-]\\d{4}$"), "US"},
        // European date formats (DD.MM.YYYY, DD/MM/YYYY, DD-MM-YYYY)
        {Pattern.compile("^\\d{1,2}[./\\-]\\d{1,2}[./\\-]\\d{4}$"), "European"},
        // Short year formats (DD.MM.YY, MM/DD/YY, YY-MM-DD)
        {Pattern.compile("^\\d{1,2}[./\\-]\\d{1,2}[./\\-]\\d{2}$"), "European"},
        {Pattern.compile("^\\d{2}[-/]\\d{1,2}[-/]\\d{1,2}$"), "ISO"},
        // Compact formats (YYYYMMDD, DDMMYYYY, MMDDYYYY)
        {Pattern.compile("^\\d{8}$"), "ISO"},
    };

    private final Setting setting;
    private final Stat stat;

    public DmpDateDetector(Setting setting) {
        super(setting, new Stat());
        this.setting = setting;
        this.stat = (Stat) baseStat;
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
