/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv;

import org.dmp.data.transfer.csv.detect.DmpAbstractDetector;
import org.dmp.data.transfer.csv.detect.DmpBooleanDetector;
import org.dmp.data.transfer.csv.detect.DmpDateDetector;
import org.dmp.data.transfer.csv.detect.DmpDecimalDetector;
import org.dmp.data.transfer.csv.detect.DmpFloatDetector;
import org.dmp.data.transfer.csv.detect.DmpIntegerDetector;
import org.dmp.data.transfer.csv.detect.DmpIntervalDetector;
import org.dmp.data.transfer.csv.detect.DmpJsonDetector;
import org.dmp.data.transfer.csv.detect.DmpTimeDetector;
import org.dmp.data.transfer.csv.detect.DmpTimestampDetector;
import org.dmp.data.transfer.csv.detect.DmpTimestampTzDetector;
import org.dmp.data.transfer.csv.detect.DmpTypeDetector;
import org.dmp.data.transfer.csv.detect.DmpTypeSetting;
import org.dmp.data.transfer.csv.detect.DmpUuidDetector;
import org.dmp.data.transfer.csv.detect.DmpVarcharDetector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Port of CsvAnalyzerSetting (+ default_setting + _post_initialization).
 */
public class DmpCsvAnalyzerSetting {

    public boolean enable = false;
    public int sampleBytes = 8192;
    public boolean samplePrint = false;
    public String encoding;
    public List<String> possibleEncodings = new ArrayList<>();
    public List<String> possibleLineDelimiters = new ArrayList<>();
    public List<String> possibleColumnDelimiters;
    public Double minCoverageThreshold;
    public Boolean nullOnly;
    public Boolean varcharOnly;
    public boolean dataDebug = false;
    public DmpDialectOverride dialect = new DmpDialectOverride();
    public DmpHeaderDetectSetting header = new DmpHeaderDetectSetting();

    public DmpVarcharDetector.Setting varcharSetting = new DmpVarcharDetector.Setting();
    public DmpUuidDetector.Setting uuidSetting = new DmpUuidDetector.Setting();
    public DmpBooleanDetector.Setting booleanSetting = new DmpBooleanDetector.Setting();
    public DmpIntegerDetector.Setting integerSetting = new DmpIntegerDetector.Setting();
    public DmpFloatDetector.Setting floatSetting = new DmpFloatDetector.Setting();
    public DmpDecimalDetector.Setting decimalSetting = new DmpDecimalDetector.Setting();
    public DmpTimeDetector.Setting timeSetting = new DmpTimeDetector.Setting();
    public DmpIntervalDetector.Setting intervalSetting = new DmpIntervalDetector.Setting();
    public DmpDateDetector.Setting dateSetting = new DmpDateDetector.Setting();
    public DmpTimestampDetector.Setting timestampSetting = new DmpTimestampDetector.Setting();
    public DmpTimestampTzDetector.Setting timestamptzSetting = new DmpTimestampTzDetector.Setting();
    public DmpJsonDetector.Setting jsonSetting = new DmpJsonDetector.Setting();

    /**
     * Port of CsvAnalyzerSetting.default_setting (values preserved verbatim).
     */
    public static DmpCsvAnalyzerSetting defaultSetting() {
        DmpCsvAnalyzerSetting s = new DmpCsvAnalyzerSetting();
        s.enable = false;
        s.sampleBytes = 64 * 1024;
        s.samplePrint = false;
        s.encoding = null;
        s.possibleEncodings = new ArrayList<>(Arrays.asList("utf-8", "utf-8-sig", "cp1251", "latin-1", "cp866"));
        s.possibleLineDelimiters = new ArrayList<>(Arrays.asList("\n", "\r\n", "\r"));
        s.possibleColumnDelimiters = new ArrayList<>(Arrays.asList("\t", ",", ";", "|"));
        s.minCoverageThreshold = 1.0;
        s.nullOnly = true;
        s.varcharOnly = null;
        s.dataDebug = false;

        s.header.firstRow = true;
        s.header.strip = true;
        s.header.translit = true;
        s.header.snakeCase = true;

        s.uuidSetting.enable = true;
        s.uuidSetting.priority = 1;

        s.booleanSetting.enable = true;
        s.booleanSetting.priority = 2;
        s.booleanSetting.trueValues = Arrays.asList("t", "true", "1", "yes", "y");
        s.booleanSetting.falseValues = Arrays.asList("f", "false", "0", "no", "n");

        s.timestamptzSetting.enable = true;
        s.timestamptzSetting.priority = 3;
        s.timestamptzSetting.style = null;
        s.timestamptzSetting.minPrecision = null;

        s.timestampSetting.enable = true;
        s.timestampSetting.priority = 4;
        s.timestampSetting.style = null;
        s.timestampSetting.minPrecision = null;

        s.timeSetting.enable = true;
        s.timeSetting.priority = 5;
        s.timeSetting.minPrecision = null;

        s.intervalSetting.enable = true;
        s.intervalSetting.priority = 6;
        s.intervalSetting.style = null;
        s.intervalSetting.minPrecision = null;

        s.dateSetting.enable = true;
        s.dateSetting.priority = 7;
        s.dateSetting.style = null;

        s.integerSetting.enable = true;
        s.integerSetting.priority = 8;
        s.integerSetting.minCapacity = "integer";

        s.decimalSetting.enable = true;
        s.decimalSetting.priority = 9;
        s.decimalSetting.minIntDigits = 8;
        s.decimalSetting.minScale = 8;

        s.floatSetting.enable = true;
        s.floatSetting.priority = 10;
        s.floatSetting.minCapacity = "double precision";

        s.jsonSetting.enable = true;
        s.jsonSetting.priority = 11;

        s.varcharSetting.enable = true;
        s.varcharSetting.priority = 12;
        s.varcharSetting.minPrecision = 4000;

        s.postInitialization();
        return s;
    }

    private List<DmpTypeSetting> allTypeSettings() {
        return Arrays.asList(
            varcharSetting, uuidSetting, booleanSetting,
            integerSetting, floatSetting, decimalSetting,
            timeSetting, intervalSetting, dateSetting,
            timestampSetting, timestamptzSetting, jsonSetting
        );
    }

    /**
     * Port of CsvAnalyzerSetting._post_initialization.
     */
    public void postInitialization() {
        for (DmpTypeSetting val : allTypeSettings()) {
            if (nullOnly != null && val.nullOnly == null) {
                val.nullOnly = nullOnly;
            }
            if (minCoverageThreshold != null && val.minCoverageThreshold == null) {
                val.minCoverageThreshold = minCoverageThreshold;
            }
            if (varcharOnly != null && varcharOnly && val != varcharSetting) {
                val.enable = false;
            }
            if (dataDebug) {
                val.dataDebug = true;
            }
        }
    }

    /**
     * Port of get_possible_delimiters.
     */
    public String getPossibleDelimiters() {
        if (possibleColumnDelimiters == null) {
            return null;
        }
        return String.join("", possibleColumnDelimiters);
    }

    /**
     * Detector list in the python CsvStupidAnalyzerModule order.
     */
    public DmpTypeDetector createTypeDetector() {
        return new DmpTypeDetector(Arrays.<DmpAbstractDetector>asList(
            new DmpUuidDetector(uuidSetting),
            new DmpBooleanDetector(booleanSetting),
            new DmpTimestampTzDetector(timestamptzSetting),
            new DmpTimestampDetector(timestampSetting),
            new DmpTimeDetector(timeSetting),
            new DmpIntervalDetector(intervalSetting),
            new DmpDateDetector(dateSetting),
            new DmpIntegerDetector(integerSetting),
            new DmpDecimalDetector(decimalSetting),
            new DmpFloatDetector(floatSetting),
            new DmpJsonDetector(jsonSetting),
            new DmpVarcharDetector(varcharSetting)
        ));
    }
}
