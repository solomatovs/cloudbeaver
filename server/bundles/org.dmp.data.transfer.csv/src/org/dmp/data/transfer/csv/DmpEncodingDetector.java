/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv;

import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Port of Helper.detect_encoding + Helper.calculate_encoding_score.
 * Encoding names are python codec names (utf-8-sig, cp1251, latin-1, cp866, ...)
 * mapped to Java charsets; utf-8-sig strips the BOM before decoding.
 */
public final class DmpEncodingDetector {

    private DmpEncodingDetector() {
    }

    private static final Map<String, String> PY_TO_JAVA_CHARSET = new LinkedHashMap<>();

    static {
        PY_TO_JAVA_CHARSET.put("utf-8", "UTF-8");
        PY_TO_JAVA_CHARSET.put("utf8", "UTF-8");
        PY_TO_JAVA_CHARSET.put("utf-8-sig", "UTF-8");
        PY_TO_JAVA_CHARSET.put("utf-16", "UTF-16");
        PY_TO_JAVA_CHARSET.put("utf-16-le", "UTF-16LE");
        PY_TO_JAVA_CHARSET.put("utf-16-be", "UTF-16BE");
        PY_TO_JAVA_CHARSET.put("utf-32", "UTF-32");
        PY_TO_JAVA_CHARSET.put("utf-32-le", "UTF-32LE");
        PY_TO_JAVA_CHARSET.put("utf-32-be", "UTF-32BE");
        PY_TO_JAVA_CHARSET.put("cp1251", "windows-1251");
        PY_TO_JAVA_CHARSET.put("windows-1251", "windows-1251");
        PY_TO_JAVA_CHARSET.put("cp1252", "windows-1252");
        PY_TO_JAVA_CHARSET.put("latin-1", "ISO-8859-1");
        PY_TO_JAVA_CHARSET.put("latin1", "ISO-8859-1");
        PY_TO_JAVA_CHARSET.put("iso-8859-1", "ISO-8859-1");
        PY_TO_JAVA_CHARSET.put("cp866", "IBM866");
        PY_TO_JAVA_CHARSET.put("koi8-r", "KOI8-R");
    }

    private static final byte[] BOM_UTF8 = {(byte) 0xef, (byte) 0xbb, (byte) 0xbf};
    private static final byte[] BOM_UTF16_LE = {(byte) 0xff, (byte) 0xfe};
    private static final byte[] BOM_UTF16_BE = {(byte) 0xfe, (byte) 0xff};
    private static final byte[] BOM_UTF32_LE = {(byte) 0xff, (byte) 0xfe, 0, 0};
    private static final byte[] BOM_UTF32_BE = {0, 0, (byte) 0xfe, (byte) 0xff};

    /**
     * Resolves a python codec name to a Java charset; returns null for unknown
     * names (python raises LookupError, which detect_encoding skips).
     */
    public static Charset resolveCharset(String pythonName) {
        if (pythonName == null) {
            return null;
        }
        String javaName = PY_TO_JAVA_CHARSET.get(pythonName.toLowerCase(Locale.ROOT));
        try {
            return Charset.forName(javaName != null ? javaName : pythonName);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Decodes bytes strictly (python bytes.decode(..., errors='strict')).
     * Throws CharacterCodingException on malformed input.
     */
    public static String decodeStrict(byte[] bytes, String pythonEncoding) throws CharacterCodingException {
        Charset charset = resolveCharset(pythonEncoding);
        if (charset == null) {
            throw new IllegalArgumentException("Unknown encoding: " + pythonEncoding);
        }
        byte[] input = bytes;
        if ("utf-8-sig".equalsIgnoreCase(pythonEncoding) && startsWith(bytes, BOM_UTF8)) {
            input = Arrays.copyOfRange(bytes, BOM_UTF8.length, bytes.length);
        }
        CharsetDecoder decoder = charset.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT);
        CharBuffer decoded = decoder.decode(ByteBuffer.wrap(input));
        return decoded.toString();
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * Port of Helper.detect_encoding: BOM check first, then decode+score each
     * candidate; returns the python codec name with the best score or null.
     */
    public static String detectEncoding(byte[] sample, List<String> encodings) {
        if (sample == null || sample.length == 0 || encodings == null || encodings.isEmpty()) {
            return null;
        }

        // 1. BOM check (same order as python BOM_MAP)
        if (startsWith(sample, BOM_UTF8)) {
            return "utf-8-sig";
        }
        // NB: utf-16-le BOM is a prefix of utf-32-le BOM; the python dict iterates
        // in insertion order, so utf-16-le wins for 0xFF 0xFE — ported as-is
        if (startsWith(sample, BOM_UTF16_LE)) {
            return "utf-16-le";
        }
        if (startsWith(sample, BOM_UTF16_BE)) {
            return "utf-16-be";
        }
        if (startsWith(sample, BOM_UTF32_LE)) {
            return "utf-32-le";
        }
        if (startsWith(sample, BOM_UTF32_BE)) {
            return "utf-32-be";
        }

        Map<String, Double> results = new LinkedHashMap<>();
        for (String encoding : encodings) {
            String decoded;
            try {
                decoded = decodeStrict(sample, encoding);
            } catch (Exception e) {
                continue;
            }
            results.put(encoding, calculateEncodingScore(decoded, encoding));
        }

        if (results.isEmpty()) {
            return null;
        }

        // python: best = score > 0 starting point, so an all-negative result set
        // yields None best_encoding -> ported as-is
        double score = 0;
        String bestEncoding = null;
        for (Map.Entry<String, Double> e : results.entrySet()) {
            if (e.getValue() > score) {
                bestEncoding = e.getKey();
                score = e.getValue();
            }
        }
        return bestEncoding;
    }

    // python str.isprintable(): false for Zl/Zp/Zs (except ' '), Cc/Cf/Cs/Co/Cn
    private static boolean isPrintable(char c) {
        if (c == ' ') {
            return true;
        }
        int type = Character.getType(c);
        return switch (type) {
            case Character.LINE_SEPARATOR,
                 Character.PARAGRAPH_SEPARATOR,
                 Character.SPACE_SEPARATOR,
                 Character.CONTROL,
                 Character.FORMAT,
                 Character.SURROGATE,
                 Character.PRIVATE_USE,
                 Character.UNASSIGNED -> false;
            default -> true;
        };
    }

    // python str.isspace() (covers unicode spaces incl. NBSP)
    private static boolean isSpace(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }

    private static boolean isAlphaWord(String word) {
        if (word.isEmpty()) {
            return false;
        }
        for (int i = 0; i < word.length(); i++) {
            if (!Character.isLetter(word.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /**
     * Port of Helper.calculate_encoding_score (weights preserved verbatim).
     */
    public static double calculateEncodingScore(String text, String encoding) {
        if (text == null || text.isEmpty()) {
            return 0.0;
        }

        double score = 0.0;
        int textLength = text.length();
        String encodingLower = encoding.toLowerCase(Locale.ROOT);

        // 1. replacement characters penalty
        int replacementChars = 0;
        for (int i = 0; i < textLength; i++) {
            if (text.charAt(i) == '\uFFFD') {
                replacementChars++;
            }
        }
        if (replacementChars > 0) {
            score -= replacementChars * 10;
        }

        // 2. printable ratio
        int printableCount = 0;
        for (int i = 0; i < textLength; i++) {
            if (isPrintable(text.charAt(i))) {
                printableCount++;
            }
        }
        double printableRatio = (double) printableCount / textLength;
        score += printableRatio * 50;

        // 3. character ranges
        int asciiCount = 0;
        int cyrillicCount = 0;
        int extendedLatinCount = 0;
        for (int i = 0; i < textLength; i++) {
            char c = text.charAt(i);
            if (c < 128) {
                asciiCount++;
            }
            if (c >= '\u0400' && c <= '\u04FF') {
                cyrillicCount++;
            }
            if (c >= '\u0080' && c <= '\u024F') {
                extendedLatinCount++;
            }
        }
        double asciiRatio = (double) asciiCount / textLength;
        score += asciiRatio * 10;

        if (cyrillicCount > 0) {
            double cyrillicRatio = (double) cyrillicCount / textLength;
            if (encodingLower.equals("utf-8") || encodingLower.equals("cp1251")
                || encodingLower.equals("koi8-r") || encodingLower.equals("cp866")
            ) {
                score += cyrillicRatio * 30;
            } else {
                score += cyrillicRatio * 10;
            }
        }

        if (extendedLatinCount > 0) {
            double extendedRatio = (double) extendedLatinCount / textLength;
            if (encodingLower.equals("utf-8") || encodingLower.equals("iso-8859-1")
                || encodingLower.equals("cp1252")
            ) {
                score += extendedRatio * 20;
            }
        }

        // 4. whitespace structure
        int whitespaceCount = 0;
        for (int i = 0; i < textLength; i++) {
            if (isSpace(text.charAt(i))) {
                whitespaceCount++;
            }
        }
        double whitespaceRatio = (double) whitespaceCount / textLength;
        if (whitespaceRatio >= 0.05 && whitespaceRatio <= 0.20) {
            score += 15;
        } else if (whitespaceRatio > 0.50) {
            score -= 10;
        }

        // 5. words (letter sequences longer than 1)
        String[] splitWords = text.split("\\s+");
        int totalWords = 0;
        int alphaWords = 0;
        for (String word : splitWords) {
            if (word.isEmpty()) {
                continue;
            }
            totalWords++;
            if (isAlphaWord(word) && word.length() > 1) {
                alphaWords++;
            }
        }
        if (alphaWords > 0 && totalWords > 0) {
            double wordRatio = (double) alphaWords / totalWords;
            score += wordRatio * 20;
        }

        // 6. popular encodings bonus
        if (encodingLower.equals("utf-8")) {
            score += 5;
        } else if ((encodingLower.equals("cp1251") || encodingLower.equals("koi8-r")) && cyrillicCount > 0) {
            score += 3;
        }

        // 7. control characters penalty
        int controlChars = 0;
        for (int i = 0; i < textLength; i++) {
            char c = text.charAt(i);
            if (c < 32 && c != '\t' && c != '\n' && c != '\r') {
                controlChars++;
            }
        }
        if (controlChars > 0) {
            score -= controlChars * 5;
        }

        return score;
    }
}
