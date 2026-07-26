/*
 * DMP CSV Import service.
 */
package org.dmp.service.csv.impl;

import org.jkiss.dbeaver.DBException;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * On-the-fly transcoding of the upload stream into UTF-8 — needed only for the
 * ClickHouse sink: unlike postgres COPY (ENCODING option), the ClickHouse
 * driver accepts UTF-8 input exclusively. utf-8 stays a binary passthrough
 * (utf-8-sig — minus the BOM); anything else is re-encoded through a fixed
 * 8 KB char buffer, so memory stays constant regardless of the file size.
 */
final class DmpCsvClickHouseUtf8Stream extends InputStream {

    private final Reader reader;
    private final CharsetEncoder encoder = StandardCharsets.UTF_8.newEncoder()
        .onMalformedInput(CodingErrorAction.REPLACE)
        .onUnmappableCharacter(CodingErrorAction.REPLACE);
    private final CharBuffer charBuffer = CharBuffer.allocate(8192);
    // UTF-8 needs at most 3 bytes per char (surrogate pairs: 4 bytes per 2 chars)
    private final ByteBuffer byteBuffer = ByteBuffer.allocate(8192 * 3 + 8);
    private boolean readerDrained;
    private boolean encoderFlushed;

    private DmpCsvClickHouseUtf8Stream(InputStream source, Charset sourceCharset) {
        this.reader = new InputStreamReader(source, sourceCharset);
        this.charBuffer.limit(0);
        this.byteBuffer.limit(0);
    }

    /**
     * Wraps the stream so that the ClickHouse client always receives UTF-8.
     */
    static InputStream toUtf8(InputStream source, String pythonEncoding) throws DBException, IOException {
        if (pythonEncoding == null) {
            return source;
        }
        String normalized = pythonEncoding.toLowerCase(Locale.ROOT);
        switch (normalized) {
            case "utf-8":
            case "utf8":
                return source;
            case "utf-8-sig":
                return DmpCsvPostgresTarget.stripBom(source);
            default:
                return new DmpCsvClickHouseUtf8Stream(source, charsetFor(normalized));
        }
    }

    /**
     * python codec name -> java charset.
     */
    private static Charset charsetFor(String pythonEncoding) throws DBException {
        String javaName = switch (pythonEncoding) {
            case "cp1251", "windows-1251" -> "windows-1251";
            case "cp1252", "windows-1252" -> "windows-1252";
            case "latin-1", "latin1", "iso-8859-1" -> "ISO-8859-1";
            case "cp866" -> "IBM866";
            case "koi8-r" -> "KOI8-R";
            case "utf-16-le" -> "UTF-16LE";
            case "utf-16-be" -> "UTF-16BE";
            default -> pythonEncoding;
        };
        try {
            return Charset.forName(javaName);
        } catch (Exception e) {
            throw new DBException("File encoding '" + pythonEncoding + "' is not supported for the ClickHouse import");
        }
    }

    @Override
    public int read() throws IOException {
        byte[] one = new byte[1];
        int read = read(one, 0, 1);
        return read < 0 ? -1 : one[0] & 0xFF;
    }

    @Override
    public int read(byte[] buffer, int offset, int length) throws IOException {
        if (length == 0) {
            return 0;
        }
        while (!byteBuffer.hasRemaining()) {
            if (encoderFlushed) {
                return -1;
            }
            fill();
        }
        int chunk = Math.min(length, byteBuffer.remaining());
        byteBuffer.get(buffer, offset, chunk);
        return chunk;
    }

    private void fill() throws IOException {
        charBuffer.compact();
        if (!readerDrained) {
            if (reader.read(charBuffer) < 0) {
                readerDrained = true;
            }
        }
        charBuffer.flip();

        byteBuffer.clear();
        encoder.encode(charBuffer, byteBuffer, readerDrained);
        if (readerDrained && !charBuffer.hasRemaining()) {
            encoder.flush(byteBuffer);
            encoderFlushed = true;
        }
        byteBuffer.flip();
    }

    @Override
    public void close() throws IOException {
        reader.close();
    }
}
