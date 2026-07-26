/*
 * DMP CSV Import — stream importer with automatic format detection.
 */
package org.dmp.data.transfer.csv;

import org.jkiss.code.NotNull;
import org.jkiss.dbeaver.DBException;
import org.jkiss.dbeaver.Log;
import org.jkiss.dbeaver.model.DBFetchProgress;
import org.jkiss.dbeaver.model.DBPDataKind;
import org.jkiss.dbeaver.model.DBPDataSource;
import org.jkiss.dbeaver.model.data.DBDDataReceiver;
import org.jkiss.dbeaver.model.exec.DBCExecutionContext;
import org.jkiss.dbeaver.model.exec.DBCExecutionPurpose;
import org.jkiss.dbeaver.model.exec.DBCSession;
import org.jkiss.dbeaver.model.impl.local.LocalStatement;
import org.jkiss.dbeaver.model.runtime.DBRProgressMonitor;
import org.jkiss.dbeaver.tools.transfer.IDataTransferConsumer;
import org.jkiss.dbeaver.tools.transfer.stream.StreamDataImporterColumnInfo;
import org.jkiss.dbeaver.tools.transfer.stream.StreamEntityMapping;
import org.jkiss.dbeaver.tools.transfer.stream.StreamTransferResultSet;
import org.jkiss.dbeaver.tools.transfer.stream.importer.StreamImporterAbstract;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * "CSV (auto-detect)" import processor for the stock web import dialog:
 * encoding, dialect and header are detected by DmpCsvAnalyzer, then the file
 * is parsed by the ported python csv reader and streamed into the consumer.
 * Column names for the existing-table mapping are the RAW file headers
 * (stripped only — no transliteration/snake_case, those are for new tables).
 */
public class DmpDataImporterCsv extends StreamImporterAbstract {

    private static final Log log = Log.getLog(DmpDataImporterCsv.class);

    private static final Pattern TYPE_PRECISION = Pattern.compile("\\((\\d+)");

    private static DmpCsvAnalyzerSetting createSetting() {
        DmpCsvAnalyzerSetting setting = DmpCsvAnalyzerSetting.defaultSetting();
        // mapping to an existing table goes by the names from the file
        setting.header.translit = false;
        setting.header.snakeCase = false;
        return setting;
    }

    private record Analysis(DmpPgCopyWithModel model, List<String> headers, DmpCsvDialect dialect,
                            ByteArrayOutputStream memBuffer) {
    }

    private Analysis analyze(InputStream inputStream) throws DBException {
        DmpCsvAnalyzerSetting setting = createSetting();
        DmpCsvAnalyzer analyzer = new DmpCsvAnalyzer(setting, setting.createTypeDetector());
        ByteArrayOutputStream memBuffer = new ByteArrayOutputStream();
        try {
            DmpPgCopyWithModel model = analyzer.analyze(inputStream, memBuffer);
            DmpCsvDialect dialect = new DmpCsvDialect();
            if (model.getDelimiter() != null && !model.getDelimiter().isEmpty()) {
                dialect.setDelimiter(model.getDelimiter().charAt(0));
            }
            dialect.setQuoteChar(model.getQuote() != null && !model.getQuote().isEmpty() ? model.getQuote().charAt(0) : null);
            dialect.setEscapeChar(model.getEscape() != null && !model.getEscape().isEmpty() ? model.getEscape().charAt(0) : null);
            return new Analysis(model, analyzer.getHeaders(), dialect, memBuffer);
        } catch (DmpCsvAnalyzeException | IOException e) {
            throw new DBException("CSV auto-detection failed: " + e.getMessage(), e);
        }
    }

    private Reader openReader(Analysis analysis, InputStream inputStream) throws IOException {
        // the sample buffer is replayed first, then the untouched remainder —
        // the source stream is consumed exactly once (python MemFD pipeline)
        InputStream full = DmpFdCopy.resumeStream(analysis.memBuffer(), inputStream);
        String encoding = analysis.model().getFileEncoding();
        Charset charset = DmpEncodingDetector.resolveCharset(encoding);
        if (charset == null) {
            charset = StandardCharsets.UTF_8;
        }
        if (encoding != null && encoding.toLowerCase(Locale.ROOT).equals("utf-8-sig")) {
            // skip the BOM
            full.skipNBytes(Math.min(3, analysis.memBuffer().size()));
        }
        return new BufferedReader(new InputStreamReader(
            full,
            charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPLACE)
                .onUnmappableCharacter(CodingErrorAction.REPLACE)
        ));
    }

    @NotNull
    @Override
    public List<StreamDataImporterColumnInfo> readColumnsInfo(StreamEntityMapping entityMapping, @NotNull InputStream inputStream)
        throws DBException {
        Analysis analysis = analyze(inputStream);
        List<StreamDataImporterColumnInfo> columnsInfo = new ArrayList<>();

        Map<String, String> columns = analysis.model().getColumns() != null
            ? analysis.model().getColumns()
            : Map.of();
        boolean hasHeader = Boolean.TRUE.equals(analysis.model().getHeader());

        int index = 0;
        for (Map.Entry<String, String> column : columns.entrySet()) {
            String name = column.getKey();
            String pgType = column.getValue();
            StreamDataImporterColumnInfo columnInfo = new StreamDataImporterColumnInfo(
                entityMapping,
                index++,
                name,
                mapTypeName(pgType),
                mapMaxLength(pgType),
                mapDataKind(pgType));
            columnInfo.setMappingMetadataPresent(hasHeader);
            columnsInfo.add(columnInfo);
        }
        return columnsInfo;
    }

    @Override
    public void runImport(
        @NotNull DBRProgressMonitor monitor,
        @NotNull DBPDataSource streamDataSource,
        @NotNull InputStream inputStream,
        @NotNull IDataTransferConsumer<?, ?> consumer
    ) throws DBException {
        StreamEntityMapping entityMapping = getSite().getSourceObject();
        Analysis analysis = analyze(inputStream);
        boolean hasHeader = Boolean.TRUE.equals(analysis.model().getHeader());

        DBCExecutionContext context = streamDataSource.getDefaultInstance().getDefaultContext(monitor, false);
        try (DBCSession producerSession = context.openSession(monitor, DBCExecutionPurpose.UTIL, "Transfer stream data")) {
            try (LocalStatement localStatement = new LocalStatement(producerSession, "SELECT * FROM Stream")) {
                try (StreamTransferResultSet resultSet = new StreamTransferResultSet(producerSession, localStatement, entityMapping)) {
                    DBDDataReceiver.startFetchWorkflow(consumer, producerSession, resultSet, -1, -1);

                    try (Reader reader = openReader(analysis, inputStream)) {
                        DmpCsvReader csvReader = new DmpCsvReader(analysis.dialect());
                        csvReader.begin();

                        int maxRows = getSite().getSettings().getMaxRows();
                        int targetAttrSize = entityMapping.getStreamColumns().size();
                        boolean headerSkipped = !hasHeader;
                        long lineNum = 0;
                        StringBuilder lineUnit = new StringBuilder();

                        int ch;
                        boolean eof = false;
                        while (!eof) {
                            if (monitor.isCanceled()) {
                                break;
                            }
                            ch = reader.read();
                            if (ch < 0) {
                                eof = true;
                                if (lineUnit.length() > 0) {
                                    csvReader.feedLine(lineUnit);
                                    lineUnit.setLength(0);
                                }
                                csvReader.finish();
                            } else {
                                lineUnit.append((char) ch);
                                if (ch != '\n') {
                                    continue;
                                }
                                csvReader.feedLine(lineUnit);
                                lineUnit.setLength(0);
                            }

                            for (List<String> record : csvReader.drainRecords()) {
                                if (record.isEmpty()) {
                                    // blank line
                                    continue;
                                }
                                if (!headerSkipped) {
                                    headerSkipped = true;
                                    continue;
                                }
                                if (maxRows > 0 && lineNum >= maxRows) {
                                    eof = true;
                                    break;
                                }

                                String[] line = new String[Math.max(targetAttrSize, record.size())];
                                for (int i = 0; i < record.size(); i++) {
                                    String value = record.get(i);
                                    // csv semantics: an empty cell means NULL
                                    line[i] = value.isEmpty() ? null : value;
                                }

                                resultSet.setStreamRow(line);
                                consumer.fetchRow(producerSession, resultSet);
                                lineNum++;

                                if (DBFetchProgress.monitorFetchProgress(lineNum)) {
                                    monitor.subTask(Long.toUnsignedString(lineNum) + " rows processed");
                                }
                            }
                        }
                    } catch (IOException e) {
                        throw new DBException("IO error reading CSV", e);
                    }
                }
            }
        }
    }

    private static String baseType(String pgType) {
        String base = pgType.toLowerCase(Locale.ROOT);
        int space = base.indexOf(' ');
        if (space > 0) {
            base = base.substring(0, space);
        }
        int paren = base.indexOf('(');
        if (paren > 0) {
            base = base.substring(0, paren);
        }
        return base;
    }

    private static DBPDataKind mapDataKind(String pgType) {
        return switch (baseType(pgType)) {
            case "smallint", "integer", "bigint", "decimal", "numeric", "real", "double" -> DBPDataKind.NUMERIC;
            case "boolean" -> DBPDataKind.BOOLEAN;
            case "date", "time", "timestamp", "timestamptz" -> DBPDataKind.DATETIME;
            default -> DBPDataKind.STRING;
        };
    }

    private static String mapTypeName(String pgType) {
        return switch (baseType(pgType)) {
            case "smallint", "integer" -> "INTEGER";
            case "bigint" -> "BIGINT";
            case "decimal", "numeric" -> "NUMERIC";
            case "real", "double" -> "DOUBLE";
            case "boolean" -> "BOOLEAN";
            case "date" -> "DATE";
            case "time" -> "TIME";
            case "timestamp", "timestamptz" -> "TIMESTAMP";
            default -> "VARCHAR";
        };
    }

    private static int mapMaxLength(String pgType) {
        Matcher matcher = TYPE_PRECISION.matcher(pgType);
        if (baseType(pgType).equals("varchar") && matcher.find()) {
            return Integer.parseInt(matcher.group(1));
        }
        return 1;
    }
}
