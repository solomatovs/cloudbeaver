/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv;

import java.util.ArrayList;
import java.util.List;

/**
 * Port of the CPython csv.reader parsing state machine (_csv.c, strict=False),
 * fed line by line exactly like reader(StringIO(sample)): lines are split
 * after each '\n' (keeping it), a record is emitted when the line ends with
 * the parser back in a non-continuation state. Blank lines produce empty
 * records; a bare '\r' followed by a regular character raises the same error
 * as python. QUOTE_NONNUMERIC float conversion is not performed — the
 * analyzer treats all values as strings.
 */
public class DmpCsvReader {

    private enum State {
        START_RECORD,
        START_FIELD,
        ESCAPED_CHAR,
        AFTER_ESCAPED_CRNL,
        IN_FIELD,
        IN_QUOTED_FIELD,
        ESCAPE_IN_QUOTED_FIELD,
        QUOTE_IN_QUOTED_FIELD,
        EAT_CRNL
    }

    private final DmpCsvDialect dialect;

    private List<String> fields;
    private StringBuilder field;
    private State state;
    private List<List<String>> records;

    public DmpCsvReader(DmpCsvDialect dialect) {
        this.dialect = dialect;
    }

    public List<List<String>> readAll(String data) {
        begin();
        int lineStart = 0;
        for (int i = 0; i < data.length(); i++) {
            if (data.charAt(i) == '\n') {
                feedLine(data, lineStart, i + 1);
                lineStart = i + 1;
            }
        }
        if (lineStart < data.length()) {
            feedLine(data, lineStart, data.length());
        }
        finish();
        return drainRecords();
    }

    // --- incremental API (used for streaming imports): begin() once,
    // feedLine() per line unit (including its trailing '\n'), drainRecords()
    // whenever, finish() at EOF ---

    public void begin() {
        records = new ArrayList<>();
        fields = new ArrayList<>();
        field = new StringBuilder();
        state = State.START_RECORD;
    }

    public void feedLine(CharSequence data, int from, int to) {
        for (int i = from; i < to; i++) {
            processChar(data.charAt(i));
        }
        processEol();
    }

    public void feedLine(CharSequence lineUnit) {
        feedLine(lineUnit, 0, lineUnit.length());
    }

    /**
     * EOF: _csv.c yields the pending field in non-strict mode.
     */
    public void finish() {
        if (field.length() > 0 || state == State.IN_QUOTED_FIELD) {
            saveField();
            endRecord();
            state = State.START_RECORD;
        }
    }

    public List<List<String>> drainRecords() {
        List<List<String>> result = records;
        records = new ArrayList<>();
        return result;
    }

    private boolean isQuote(char c) {
        return dialect.getQuoteChar() != null
            && c == dialect.getQuoteChar()
            && dialect.getQuoting() != DmpCsvQuoting.NONE;
    }

    private boolean isEscape(char c) {
        return dialect.getEscapeChar() != null && c == dialect.getEscapeChar();
    }

    private void processChar(char c) {
        switch (state) {
            case START_RECORD:
                if (c == '\n' || c == '\r') {
                    state = State.EAT_CRNL;
                    return;
                }
                state = State.START_FIELD;
                processChar(c);
                return;
            case START_FIELD:
                if (c == '\n' || c == '\r') {
                    saveField();
                    state = State.EAT_CRNL;
                } else if (isQuote(c)) {
                    state = State.IN_QUOTED_FIELD;
                } else if (isEscape(c)) {
                    state = State.ESCAPED_CHAR;
                } else if (c == ' ' && dialect.isSkipInitialSpace()) {
                    // ignore
                } else if (c == dialect.getDelimiter()) {
                    saveField();
                } else {
                    field.append(c);
                    state = State.IN_FIELD;
                }
                return;
            case ESCAPED_CHAR:
                if (c == '\n' || c == '\r') {
                    field.append(c);
                    state = State.AFTER_ESCAPED_CRNL;
                } else {
                    field.append(c);
                    state = State.IN_FIELD;
                }
                return;
            case AFTER_ESCAPED_CRNL:
                // python falls through to the IN_FIELD handling
                state = State.IN_FIELD;
                processChar(c);
                return;
            case IN_FIELD:
                if (c == '\n' || c == '\r') {
                    saveField();
                    state = State.EAT_CRNL;
                } else if (isEscape(c)) {
                    state = State.ESCAPED_CHAR;
                } else if (c == dialect.getDelimiter()) {
                    saveField();
                    state = State.START_FIELD;
                } else {
                    field.append(c);
                }
                return;
            case IN_QUOTED_FIELD:
                if (isEscape(c)) {
                    state = State.ESCAPE_IN_QUOTED_FIELD;
                } else if (isQuote(c)) {
                    if (dialect.isDoubleQuote()) {
                        state = State.QUOTE_IN_QUOTED_FIELD;
                    } else {
                        state = State.IN_FIELD;
                    }
                } else {
                    field.append(c);
                }
                return;
            case ESCAPE_IN_QUOTED_FIELD:
                field.append(c);
                state = State.IN_QUOTED_FIELD;
                return;
            case QUOTE_IN_QUOTED_FIELD:
                if (isQuote(c)) {
                    field.append(c);
                    state = State.IN_QUOTED_FIELD;
                } else if (c == dialect.getDelimiter()) {
                    saveField();
                    state = State.START_FIELD;
                } else if (c == '\n' || c == '\r') {
                    saveField();
                    state = State.EAT_CRNL;
                } else {
                    // strict=False: accept the char as part of the field
                    field.append(c);
                    state = State.IN_FIELD;
                }
                return;
            case EAT_CRNL:
                if (c == '\n' || c == '\r') {
                    return;
                }
                throw new DmpCsvReaderException(
                    "new-line character seen in unquoted field - do you need to open the file with newline=''?");
        }
    }

    /**
     * End of a line unit (after its '\n', or the trailing chunk without one).
     * Mirrors the EOL character handling of _csv.c parse_process_char.
     */
    private void processEol() {
        switch (state) {
            case START_RECORD:
                // empty line unit: nothing accumulated, no record
                break;
            case EAT_CRNL:
                endRecord();
                state = State.START_RECORD;
                break;
            case START_FIELD:
            case IN_FIELD:
            case QUOTE_IN_QUOTED_FIELD:
                // line without a trailing newline: the record completes at EOL
                saveField();
                endRecord();
                state = State.START_RECORD;
                break;
            case ESCAPED_CHAR:
                // python: EOL after an escape adds '\n', the record continues
                field.append('\n');
                state = State.IN_FIELD;
                break;
            case ESCAPE_IN_QUOTED_FIELD:
                field.append('\n');
                state = State.IN_QUOTED_FIELD;
                break;
            case AFTER_ESCAPED_CRNL:
            case IN_QUOTED_FIELD:
                // record continues on the next line
                break;
        }
    }

    private void saveField() {
        fields.add(field.toString());
        field.setLength(0);
    }

    private void endRecord() {
        records.add(fields);
        fields = new ArrayList<>();
    }
}
