/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Port of the stock CPython csv.Sniffer (sniff + has_header). The python code
 * defines a customized CsvSniffer._guess_delimiter, but CSVAnalyzer actually
 * uses the stock Sniffer — the stock behavior is ported (agreed 2026-07-24).
 */
public class DmpCsvSniffer {

    private static final char[] PREFERRED = {',', '\t', ';', ' ', ':'};

    private static final int REGEX_FLAGS = Pattern.DOTALL | Pattern.MULTILINE | Pattern.UNICODE_CHARACTER_CLASS;

    // Port of _guess_quote_and_delimiter patterns (same order)
    private static final Pattern[] QUOTE_PATTERNS = {
        Pattern.compile("(?<delim>[^\\w\\n\"'])(?<space> ?)(?<quote>[\"']).*?\\k<quote>\\k<delim>", REGEX_FLAGS),
        Pattern.compile("(?:^|\\n)(?<quote>[\"']).*?\\k<quote>(?<delim>[^\\w\\n\"'])(?<space> ?)", REGEX_FLAGS),
        Pattern.compile("(?<delim>[^\\w\\n\"'])(?<space> ?)(?<quote>[\"']).*?\\k<quote>(?:$|\\n)", REGEX_FLAGS),
        Pattern.compile("(?:^|\\n)(?<quote>[\"']).*?\\k<quote>(?:$|\\n)", REGEX_FLAGS),
    };
    // whether each pattern contains the delim/space groups
    private static final boolean[] PATTERN_HAS_DELIM = {true, true, true, false};
    private static final boolean[] PATTERN_HAS_SPACE = {true, true, true, false};

    /**
     * Port of Sniffer.sniff. Returns null instead of raising csv.Error when the
     * delimiter cannot be determined (CSVAnalyzer._detect_dialect catches the
     * error and returns None).
     */
    public DmpCsvDialect sniff(String sample, String delimiters) {
        QuoteGuess guess = guessQuoteAndDelimiter(sample, delimiters);
        String quoteChar = guess.quoteChar;
        boolean doubleQuote = guess.doubleQuote;
        String delimiter = guess.delimiter;
        boolean skipInitialSpace = guess.skipInitialSpace;

        if (delimiter == null || delimiter.isEmpty()) {
            DelimGuess delimGuess = guessDelimiter(sample, delimiters);
            delimiter = delimGuess.delimiter;
            skipInitialSpace = delimGuess.skipInitialSpace;
        }

        if (delimiter == null || delimiter.isEmpty()) {
            return null;
        }

        DmpCsvDialect dialect = new DmpCsvDialect();
        dialect.setLineTerminator("\r\n");
        dialect.setQuoting(DmpCsvQuoting.MINIMAL);
        dialect.setDoubleQuote(doubleQuote);
        dialect.setDelimiter(delimiter.charAt(0));
        dialect.setQuoteChar((quoteChar == null || quoteChar.isEmpty()) ? '"' : quoteChar.charAt(0));
        dialect.setSkipInitialSpace(skipInitialSpace);
        return dialect;
    }

    private static class QuoteGuess {
        String quoteChar = "";
        boolean doubleQuote = false;
        String delimiter = "";
        boolean skipInitialSpace = false;
    }

    private static class DelimGuess {
        String delimiter = "";
        boolean skipInitialSpace = false;
    }

    /**
     * Port of Sniffer._guess_quote_and_delimiter.
     */
    private QuoteGuess guessQuoteAndDelimiter(String data, String delimiters) {
        QuoteGuess res = new QuoteGuess();

        int patternIndex = -1;
        List<String[]> matches = new ArrayList<>(); // [quote, delim, space]
        for (int p = 0; p < QUOTE_PATTERNS.length; p++) {
            matches.clear();
            Matcher m = QUOTE_PATTERNS[p].matcher(data);
            while (m.find()) {
                String quote = m.group("quote");
                String delim = PATTERN_HAS_DELIM[p] ? m.group("delim") : null;
                String space = PATTERN_HAS_SPACE[p] ? m.group("space") : null;
                matches.add(new String[]{quote, delim, space});
            }
            if (!matches.isEmpty()) {
                patternIndex = p;
                break;
            }
        }

        if (matches.isEmpty()) {
            return res;
        }

        Map<String, Integer> quotes = new LinkedHashMap<>();
        Map<String, Integer> delims = new LinkedHashMap<>();
        int spaces = 0;
        for (String[] m : matches) {
            String quoteKey = m[0];
            if (quoteKey != null && !quoteKey.isEmpty()) {
                quotes.merge(quoteKey, 1, Integer::sum);
            }
            if (!PATTERN_HAS_DELIM[patternIndex]) {
                continue;
            }
            String delimKey = m[1];
            if (delimKey != null && !delimKey.isEmpty()
                && (delimiters == null || delimiters.contains(delimKey))
            ) {
                delims.merge(delimKey, 1, Integer::sum);
            }
            String space = m[2];
            if (space != null && !space.isEmpty()) {
                spaces++;
            }
        }

        String quoteChar = maxByValue(quotes);

        String delim;
        boolean skipInitialSpace;
        if (!delims.isEmpty()) {
            delim = maxByValue(delims);
            skipInitialSpace = delims.get(delim) == spaces;
            if ("\n".equals(delim)) {
                // most likely a file with a single column
                delim = "";
            }
        } else {
            delim = "";
            skipInitialSpace = false;
        }

        // if we see an extra quote between delimiters, we've got a double quoted format
        Pattern dqPattern = Pattern.compile(
            "((" + Pattern.quote(delim) + ")|^)\\W*" + Pattern.quote(quoteChar)
                + "[^" + escapeForCharClass(delim) + "\\n]*" + Pattern.quote(quoteChar)
                + "[^" + escapeForCharClass(delim) + "\\n]*" + Pattern.quote(quoteChar)
                + "\\W*((" + Pattern.quote(delim) + ")|$)",
            Pattern.MULTILINE | Pattern.UNICODE_CHARACTER_CLASS
        );
        boolean doubleQuote = dqPattern.matcher(data).find();

        res.quoteChar = quoteChar;
        res.doubleQuote = doubleQuote;
        res.delimiter = delim;
        res.skipInitialSpace = skipInitialSpace;
        return res;
    }

    private static String escapeForCharClass(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            if ("\\^]-[&".indexOf(c) >= 0) {
                sb.append('\\');
            }
            sb.append(c);
        }
        return sb.toString();
    }

    private static String maxByValue(Map<String, Integer> counts) {
        String best = "";
        int bestCount = Integer.MIN_VALUE;
        for (Map.Entry<String, Integer> e : counts.entrySet()) {
            if (e.getValue() > bestCount) {
                best = e.getKey();
                bestCount = e.getValue();
            }
        }
        return best;
    }

    /**
     * Port of Sniffer._guess_delimiter (stock frequency-table algorithm).
     */
    private DelimGuess guessDelimiter(String rawData, String delimiters) {
        DelimGuess res = new DelimGuess();

        List<String> data = new ArrayList<>();
        for (String line : rawData.split("\n", -1)) {
            if (!line.isEmpty()) {
                data.add(line);
            }
        }
        if (data.isEmpty()) {
            return res;
        }

        // 7-bit ASCII
        char[] ascii = new char[127];
        for (int c = 0; c < 127; c++) {
            ascii[c] = (char) c;
        }

        int chunkLength = Math.min(10, data.size());
        int iteration = 0;
        Map<Character, Map<Integer, Integer>> charFrequency = new HashMap<>();
        Map<Character, int[]> modes = new HashMap<>(); // [frequency, adjusted count]
        Map<Character, int[]> delims = new LinkedHashMap<>();
        int start = 0;
        int end = chunkLength;

        while (start < data.size()) {
            iteration++;
            for (int li = start; li < Math.min(end, data.size()); li++) {
                String line = data.get(li);
                for (char ch : ascii) {
                    Map<Integer, Integer> metaFrequency = charFrequency.computeIfAbsent(ch, k -> new HashMap<>());
                    int freq = countChar(line, ch);
                    metaFrequency.merge(freq, 1, Integer::sum);
                }
            }

            for (Map.Entry<Character, Map<Integer, Integer>> entry : charFrequency.entrySet()) {
                List<Map.Entry<Integer, Integer>> items = new ArrayList<>(entry.getValue().entrySet());
                if (items.size() == 1 && items.get(0).getKey() == 0) {
                    continue;
                }
                if (items.size() > 1) {
                    Map.Entry<Integer, Integer> mode = items.get(0);
                    for (Map.Entry<Integer, Integer> item : items) {
                        if (item.getValue() > mode.getValue()) {
                            mode = item;
                        }
                    }
                    int othersSum = 0;
                    for (Map.Entry<Integer, Integer> item : items) {
                        if (item != mode) {
                            othersSum += item.getValue();
                        }
                    }
                    modes.put(entry.getKey(), new int[]{mode.getKey(), mode.getValue() - othersSum});
                } else {
                    modes.put(entry.getKey(), new int[]{items.get(0).getKey(), items.get(0).getValue()});
                }
            }

            double total = Math.min((long) chunkLength * iteration, data.size());
            double consistency = 1.0;
            double threshold = 0.9;
            while (delims.isEmpty() && consistency >= threshold) {
                for (Map.Entry<Character, int[]> e : modes.entrySet()) {
                    int[] v = e.getValue();
                    if (v[0] > 0 && v[1] > 0) {
                        if ((v[1] / total) >= consistency
                            && (delimiters == null || delimiters.indexOf(e.getKey()) >= 0)
                        ) {
                            delims.put(e.getKey(), v);
                        }
                    }
                }
                consistency -= 0.01;
            }

            if (delims.size() == 1) {
                char delim = delims.keySet().iterator().next();
                res.delimiter = String.valueOf(delim);
                res.skipInitialSpace = countChar(data.get(0), delim) == countSubstring(data.get(0), delim + " ");
                return res;
            }

            start = end;
            end += chunkLength;
        }

        if (delims.isEmpty()) {
            return res;
        }

        if (delims.size() > 1) {
            for (char d : PREFERRED) {
                if (delims.containsKey(d)) {
                    res.delimiter = String.valueOf(d);
                    res.skipInitialSpace = countChar(data.get(0), d) == countSubstring(data.get(0), d + " ");
                    return res;
                }
            }
        }

        // pick the character that dominates: sort by ((frequency, count), char)
        char bestDelim = 0;
        int[] bestValue = null;
        for (Map.Entry<Character, int[]> e : delims.entrySet()) {
            if (bestValue == null || compareDelimEntry(e.getValue(), e.getKey(), bestValue, bestDelim) > 0) {
                bestValue = e.getValue();
                bestDelim = e.getKey();
            }
        }
        res.delimiter = String.valueOf(bestDelim);
        res.skipInitialSpace = countChar(data.get(0), bestDelim) == countSubstring(data.get(0), bestDelim + " ");
        return res;
    }

    private static int compareDelimEntry(int[] v1, char c1, int[] v2, char c2) {
        if (v1[0] != v2[0]) {
            return Integer.compare(v1[0], v2[0]);
        }
        if (v1[1] != v2[1]) {
            return Integer.compare(v1[1], v2[1]);
        }
        return Character.compare(c1, c2);
    }

    private static int countChar(String s, char c) {
        int count = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == c) {
                count++;
            }
        }
        return count;
    }

    private static int countSubstring(String s, String sub) {
        int count = 0;
        int idx = 0;
        while ((idx = s.indexOf(sub, idx)) >= 0) {
            count++;
            idx += sub.length();
        }
        return count;
    }

    // marker for has_header column classification: python 3.11 tries complex()
    // and falls back to the string length
    private static final Object TYPE_COMPLEX = new Object();

    // python complex() string grammar: float part (digits with optional
    // underscores, exponent, inf/nan) as real, imaginary or real+imaginary,
    // optionally in parentheses
    private static final String PY_DIGITS = "\\d(?:_?\\d)*";
    private static final String PY_FLOAT_PART =
        "(?:(?:" + PY_DIGITS + "\\.?(?:" + PY_DIGITS + ")?|\\." + PY_DIGITS + ")(?:[eE][+-]?" + PY_DIGITS + ")?"
            + "|inf(?:inity)?|nan)";
    private static final Pattern PY_COMPLEX = Pattern.compile(
        "^[+-]?(?:" + PY_FLOAT_PART + "(?:[+-](?:" + PY_FLOAT_PART + ")?[jJ])?|(?:" + PY_FLOAT_PART + ")?[jJ])$",
        Pattern.CASE_INSENSITIVE);

    // python complex(cell): surrounding whitespace and one pair of parentheses allowed
    private static boolean isPyComplex(String cell) {
        String s = cell.strip();
        if (s.length() >= 2 && s.charAt(0) == '(' && s.charAt(s.length() - 1) == ')') {
            s = s.substring(1, s.length() - 1);
        }
        return PY_COMPLEX.matcher(s).matches();
    }

    /**
     * Port of Sniffer.has_header (python 3.11). The internal sniff runs without
     * a delimiters restriction, exactly like the stock code.
     */
    public boolean hasHeader(String sample) {
        DmpCsvDialect dialect = sniff(sample, null);
        if (dialect == null) {
            return false;
        }
        List<List<String>> rows = new DmpCsvReader(dialect).readAll(sample);
        if (rows.isEmpty()) {
            return false;
        }
        List<String> header = rows.get(0);
        int columns = header.size();
        Map<Integer, Object> columnTypes = new LinkedHashMap<>();
        for (int i = 0; i < columns; i++) {
            columnTypes.put(i, null);
        }

        int checked = 0;
        for (int r = 1; r < rows.size(); r++) {
            if (checked > 20) {
                break;
            }
            checked++;
            List<String> row = rows.get(r);
            if (row.size() != columns) {
                continue;
            }
            for (Integer col : new ArrayList<>(columnTypes.keySet())) {
                String cell = row.get(col);
                Object thisType = isPyComplex(cell) ? TYPE_COMPLEX : cell.length();
                Object known = columnTypes.get(col);
                if (!thisType.equals(known)) {
                    if (known == null) {
                        columnTypes.put(col, thisType);
                    } else {
                        columnTypes.remove(col);
                    }
                }
            }
        }

        int hasHeader = 0;
        for (Map.Entry<Integer, Object> e : columnTypes.entrySet()) {
            String headerCell = header.get(e.getKey());
            Object colType = e.getValue();
            if (colType instanceof Integer length) {
                if (headerCell.length() != length) {
                    hasHeader++;
                } else {
                    hasHeader--;
                }
            } else if (colType == TYPE_COMPLEX) {
                if (isPyComplex(headerCell)) {
                    hasHeader--;
                } else {
                    hasHeader++;
                }
            } else {
                // colType is None (no consistent data seen): python calls
                // None(header[col]) which raises TypeError, and the except
                // branch votes FOR the header
                hasHeader++;
            }
        }
        return hasHeader > 0;
    }
}
