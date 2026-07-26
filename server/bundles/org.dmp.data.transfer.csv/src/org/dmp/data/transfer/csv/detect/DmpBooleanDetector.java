/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv.detect;

import org.dmp.data.transfer.csv.DmpPgCopyWithModel;

import java.util.Arrays;
import java.util.List;

/**
 * Port of BooleanDetector / BooleanTypeSetting / BooleanDetectorStat / BooleanType.
 * NB: like the python code, values are matched against true/false lists exactly
 * (case-sensitive, no lower()).
 */
public class DmpBooleanDetector extends DmpAbstractDetector {

    public static class Setting extends DmpTypeSetting {
        public List<String> trueValues = Arrays.asList("t", "true", "1", "yes", "y");
        public List<String> falseValues = Arrays.asList("f", "false", "0", "no", "n");
    }

    public static class Stat extends DmpDetectorStat {
        public int trueCount;
        public int falseCount;

        @Override
        public void resetStat() {
            super.resetStat();
            trueCount = 0;
            falseCount = 0;
        }

        @Override
        public String printStat(boolean dataDebug) {
            return "true_count: " + trueCount + ", false_count: " + falseCount + ", " + super.printStat(dataDebug);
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
            return wrapNullable(setting, stat, "boolean");
        }

        @Override
        public String toString() {
            return name + " " + getType() + " (" + stat.printStat(setting.dataDebug) + ")";
        }
    }

    private final Setting setting;
    private final Stat stat;

    public DmpBooleanDetector(Setting setting) {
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

        if (setting.trueValues.contains(value)) {
            stat.trueCount++;
            stat.detectCount++;
        } else if (setting.falseValues.contains(value)) {
            stat.falseCount++;
            stat.detectCount++;
        }
    }

    @Override
    public DmpColumnType selectBestType(String name) {
        return new Type(name, setting, stat);
    }
}
