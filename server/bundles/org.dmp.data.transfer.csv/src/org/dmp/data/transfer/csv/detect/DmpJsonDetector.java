/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv.detect;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import org.dmp.data.transfer.csv.DmpPgCopyWithModel;

import java.io.StringReader;

/**
 * Port of JsonDetector / JsonTypeSetting / JsonDetectorStat / JsonType.
 * python json.loads -> strict gson parse (NaN/Infinity are not accepted,
 * see plan.md deviations).
 */
public class DmpJsonDetector extends DmpAbstractDetector {

    public static class Setting extends DmpTypeSetting {
    }

    public static class Stat extends DmpDetectorStat {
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
            return wrapNullable(setting, stat, "json");
        }

        @Override
        public String toString() {
            return name + " " + getType() + " (" + stat.printStat(setting.dataDebug) + ")";
        }
    }

    private final Setting setting;
    private final Stat stat;

    public DmpJsonDetector(Setting setting) {
        super(setting, new Stat());
        this.setting = setting;
        this.stat = (Stat) baseStat;
    }

    private static boolean isValidJson(String value) {
        try (JsonReader reader = new JsonReader(new StringReader(value))) {
            reader.setStrictness(com.google.gson.Strictness.STRICT);
            reader.skipValue();
            return reader.peek() == JsonToken.END_DOCUMENT;
        } catch (Exception e) {
            return false;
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

        if (isValidJson(value)) {
            stat.detectCount++;
        }
    }

    @Override
    public DmpColumnType selectBestType(String name) {
        return new Type(name, setting, stat);
    }
}
