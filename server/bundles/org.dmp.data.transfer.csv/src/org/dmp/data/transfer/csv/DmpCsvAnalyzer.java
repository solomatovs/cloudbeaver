/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv;

import org.jkiss.dbeaver.Log;
import org.dmp.data.transfer.csv.detect.DmpColumnType;
import org.dmp.data.transfer.csv.detect.DmpTypeDetector;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Port of CSVAnalyzer.detect_csv_setting with the same streaming contract as
 * the python pipeline: the source is read exactly once and in binary mode.
 * The sample (sample_bytes + up to a line delimiter) is copied from the source
 * stream into a memory buffer (mem_fd analog) via DmpFdCopy; analysis runs on
 * the buffered bytes only. The downstream import must consume
 * {@link DmpFdCopy#resumeStream} — buffer first, then the untouched remainder
 * of the source stream.
 */
public class DmpCsvAnalyzer {

    private static final Log log = Log.getLog(DmpCsvAnalyzer.class);

    private final DmpCsvAnalyzerSetting setting;
    private final DmpTypeDetector typeDetector;

    private List<String> headers;

    public DmpCsvAnalyzer(DmpCsvAnalyzerSetting setting, DmpTypeDetector typeDetector) {
        this.setting = setting;
        this.typeDetector = typeDetector;
    }

    public List<String> getHeaders() {
        return headers;
    }

    /**
     * The charset used to encode possible_line_delimiters for the byte-wise
     * sample copy (python: posible_encoding in detect_csv_setting).
     */
    private Charset delimiterCharset() {
        String possibleEncoding = setting.encoding;
        if (possibleEncoding == null) {
            if (setting.possibleEncodings != null && !setting.possibleEncodings.isEmpty()) {
                possibleEncoding = setting.possibleEncodings.get(0);
            } else {
                possibleEncoding = "utf-8";
            }
        }
        Charset charset = DmpEncodingDetector.resolveCharset(possibleEncoding);
        return charset != null ? charset : StandardCharsets.UTF_8;
    }

    /**
     * Port of CSVAnalyzer.detect_csv_setting. Consumes the sample from
     * {@code source} into {@code memBuffer} (single pass, binary); the caller
     * continues with DmpFdCopy.resumeStream(memBuffer, source).
     */
    public DmpPgCopyWithModel analyze(InputStream source, ByteArrayOutputStream memBuffer)
        throws DmpCsvAnalyzeException, IOException {
        log.info("read " + setting.sampleBytes + " bytes...");
        List<byte[]> byteDelimiters = DmpFdCopy.validateDelimiters(setting.possibleLineDelimiters, delimiterCharset());
        DmpFdCopy.rawCopyUntilDelimiter(source, memBuffer, byteDelimiters, setting.sampleBytes);
        byte[] readBytes = memBuffer.toByteArray();

        String encoding;
        if (setting.encoding != null) {
            log.info("use a pre-set encoding: '" + setting.encoding + "'");
            encoding = setting.encoding;
        } else {
            log.info("determine the encoding from the list: " + setting.possibleEncodings);
            encoding = DmpEncodingDetector.detectEncoding(readBytes, setting.possibleEncodings);
            if (encoding == null) {
                throw new DmpCsvAnalyzeException(
                    "The encoding could not be detected. Use the 'possible_encodings' parameter"
                        + " to explicitly specify the encoding of the file.");
            }
        }

        String sample;
        try {
            log.info("decoding csv sample using: '" + encoding + "'...");
            sample = DmpEncodingDetector.decodeStrict(readBytes, encoding);
        } catch (Exception e) {
            throw new DmpCsvAnalyzeException(
                "The file may have an encoding other than '" + encoding
                    + "'. Try using a different encoding, using parameter 'encoding'", e);
        }

        DmpPgCopyWithModel model = new DmpPgCopyWithModel();
        model.loadEncoding(encoding);

        log.info("identify the csv dialect...");
        DmpCsvDialect dialect = new DmpCsvSniffer().sniff(sample, setting.getPossibleDelimiters());
        if (dialect == null) {
            log.info("csv dialect could not be detected automatically."
                + " Try passing the intended delimiter through the 'possible_column_delimiters' argument");
            if (setting.dialect != null && !setting.dialect.isEmpty()) {
                dialect = setting.dialect.toDialect();
            }
            // NB python quirk ported as-is: when the dialect is built from user
            // preferences, model.load_dialect is not called
        } else {
            if (setting.dialect != null && !setting.dialect.isEmpty()) {
                setting.dialect.applyTo(dialect);
            }
            log.info("csv dialect is selected " + dialect.toMap());
            model.loadDialect(dialect);
        }

        if (dialect != null) {
            log.info("determine headers csv sample...");
            boolean hasHeader = detectHasHeader(sample);
            model.loadHasHeader(hasHeader);

            List<List<String>> rows = new DmpCsvReader(dialect).readAll(sample);
            if (!rows.isEmpty()) {
                if (hasHeader) {
                    List<String> headerRow = rows.get(0);
                    rows = rows.subList(1, rows.size());
                    this.headers = headersTransform(headerRow);
                }

                List<List<String>> columns = transposeRowsToColumns(rows);
                log.info("determine columns csv sample...");
                detectTypes(model, columns);
            }
        }

        return model;
    }

    /**
     * Port of _detect_has_header.
     */
    private boolean detectHasHeader(String sample) {
        if (setting.header != null && setting.header.firstRow != null) {
            return setting.header.firstRow;
        }
        try {
            return new DmpCsvSniffer().hasHeader(sample);
        } catch (DmpCsvReaderException e) {
            // python catches csv.Error around sniffer.has_header
            return false;
        }
    }

    /**
     * Port of _headers_transform.
     */
    private List<String> headersTransform(List<String> headerRow) {
        List<String> result = new ArrayList<>(headerRow);
        if (setting.header != null && !result.isEmpty()) {
            if (Boolean.TRUE.equals(setting.header.strip)) {
                result.replaceAll(String::strip);
                log.info("header strip is enable: " + result);
            }
            if (Boolean.TRUE.equals(setting.header.translit)) {
                result.replaceAll(DmpHeaderTransforms::ruTranslit);
                log.info("header translit is enable: " + result);
            }
            if (Boolean.TRUE.equals(setting.header.snakeCase)) {
                result.replaceAll(DmpHeaderTransforms::toSnakeCase);
                log.info("header snake_case is enable: " + result);
            }
        }
        return result;
    }

    /**
     * Port of _header_name.
     */
    private String headerName(int columnNumber) {
        if (headers == null || columnNumber < 0 || columnNumber >= headers.size()) {
            return "col" + columnNumber;
        }
        return headers.get(columnNumber);
    }

    /**
     * Port of _transposition_rows_to_columns (itertools.zip_longest, fill None).
     */
    static List<List<String>> transposeRowsToColumns(List<List<String>> rows) {
        int maxColumns = 0;
        for (List<String> row : rows) {
            maxColumns = Math.max(maxColumns, row.size());
        }
        List<List<String>> columns = new ArrayList<>();
        for (int col = 0; col < maxColumns; col++) {
            List<String> column = new ArrayList<>(rows.size());
            for (List<String> row : rows) {
                column.add(col < row.size() ? row.get(col) : null);
            }
            columns.add(column);
        }
        return columns;
    }

    /**
     * Port of _detect_types.
     */
    private void detectTypes(DmpPgCopyWithModel model, List<List<String>> columns) {
        for (int columnNum = 0; columnNum < columns.size(); columnNum++) {
            String colName = headerName(columnNum);
            typeDetector.analyzeColumn(columns.get(columnNum));
            DmpColumnType column = typeDetector.selectBestType(colName);
            log.info(String.valueOf(column));
            column.save(model);
        }
    }
}
