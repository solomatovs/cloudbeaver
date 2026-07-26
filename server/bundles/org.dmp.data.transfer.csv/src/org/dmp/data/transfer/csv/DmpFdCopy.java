/*
 * DMP CSV Import — port of airflow gun/csv.
 */
package org.dmp.data.transfer.csv;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.SequenceInputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Port of _fd_copy (raw_copy / raw_copy_until_delimiter / _validate_delimiters).
 * Everything is binary: the source stream is consumed exactly once, the sample
 * lands in a memory buffer (mem_fd analog) and the import later streams the
 * buffer content followed by the untouched remainder of the source.
 */
public final class DmpFdCopy {

    private DmpFdCopy() {
    }

    /**
     * Port of _validate_delimiters: encode with the given charset, longest first.
     */
    public static List<byte[]> validateDelimiters(List<String> delimiters, Charset encoding) {
        List<byte[]> result = new ArrayList<>();
        for (String delimiter : delimiters) {
            result.add(delimiter.getBytes(encoding));
        }
        result.sort(Comparator.comparingInt((byte[] d) -> d.length).reversed());
        return result;
    }

    /**
     * Port of raw_copy limited by length: copies up to {@code length} bytes
     * (stops early on EOF).
     */
    public static void rawCopy(InputStream in, OutputStream out, long length) throws IOException {
        byte[] buffer = new byte[8192];
        long remaining = length;
        while (remaining > 0) {
            int chunk = (int) Math.min(buffer.length, remaining);
            int read = in.read(buffer, 0, chunk);
            if (read < 0) {
                break;
            }
            out.write(buffer, 0, read);
            remaining -= read;
        }
    }

    /**
     * Port of raw_copy_until_delimiter: copy min_bytes, then byte-by-byte until
     * one of the delimiter byte patterns is seen in the sliding window
     * (the delimiter itself is copied too).
     */
    public static void rawCopyUntilDelimiter(
        InputStream in,
        OutputStream out,
        List<byte[]> byteDelimiters,
        long minBytes
    ) throws IOException {
        if (minBytes > 0) {
            rawCopy(in, out, minBytes);
        }

        int maxLen = 0;
        for (byte[] delimiter : byteDelimiters) {
            maxLen = Math.max(maxLen, delimiter.length);
        }
        if (maxLen == 0) {
            return;
        }

        byte[] window = new byte[maxLen];
        int idx = 0;
        boolean isFull = false;
        boolean matched = false;

        while (!matched) {
            int b = in.read();
            if (b < 0) {
                break;
            }
            out.write(b);

            if (isFull) {
                System.arraycopy(window, 1, window, 0, idx);
            }
            window[idx] = (byte) b;

            for (byte[] delimiter : byteDelimiters) {
                int targetLen = delimiter.length;
                if (targetLen > idx + 1) {
                    continue;
                }
                boolean equal = true;
                for (int i = 0; i < targetLen; i++) {
                    if (window[idx + 1 - targetLen + i] != delimiter[i]) {
                        equal = false;
                        break;
                    }
                }
                if (equal) {
                    matched = true;
                }
            }
            if (matched) {
                break;
            }

            if (maxLen - idx == 1) {
                isFull = true;
            } else {
                idx++;
            }
        }
    }

    /**
     * The python "seek mem_fd to 0 and keep reading read_fd" step: the sample
     * buffer is replayed first, then the untouched remainder of the source.
     */
    public static InputStream resumeStream(ByteArrayOutputStream memBuffer, InputStream source) {
        return new SequenceInputStream(new ByteArrayInputStream(memBuffer.toByteArray()), source);
    }
}
