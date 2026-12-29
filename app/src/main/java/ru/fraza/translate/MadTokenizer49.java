package ru.fraza.translate;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;

/** SentencePiece Unigram for google/madlad400-3b-mt. Immutable after initialization. */
public final class MadTokenizer49 {
    private static final int VOCAB = 256000;
    private static final int BYTE = 549, NORMAL = 805;
    private final int[] offsets, first, words;
    private final byte[] strings, labels;
    private final float[] scores;
    private final float maximum, fallback;

    /** Reads the complete packed table. Ownership of the stream stays with the caller. */
    public MadTokenizer49(InputStream data) throws IOException {
        InputStream source = new FilterInputStream(data) {
            @Override public void close() { /* caller owns stream */ }
        };
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                new GZIPInputStream(source, 16384), 32768))) {
            if (in.readInt() != 0x4d443439) throw new IOException("Invalid MD49 header");
            int nodes = in.readInt(), bytes = in.readInt();
            if (nodes != 583524 || bytes != 2102792) throw new IOException("Invalid MD49 dimensions");
            offsets = readInts(in, VOCAB + 1);
            if (offsets[0] != 0 || offsets[VOCAB] != bytes)
                throw new IOException("Invalid MD49 vocabulary");
            strings = new byte[bytes];
            in.readFully(strings);
            scores = new float[VOCAB];
            float min = 0, max = Float.NEGATIVE_INFINITY;
            for (int i = 0; i < VOCAB; i++) {
                scores[i] = in.readFloat();
                if (offsets[i + 1] <= offsets[i] || !Float.isFinite(scores[i]) ||
                        (i < NORMAL ? scores[i] != 0 : scores[i] >= 0))
                    throw new IOException("Corrupt MD49 vocabulary");
                if (i >= NORMAL) {
                    min = Math.min(min, scores[i]);
                    max = Math.max(max, scores[i]);
                }
            }
            maximum = max;
            fallback = min - 10f;
            first = readInts(in, nodes + 1);
            labels = new byte[nodes];
            in.readFully(labels);
            words = readInts(in, nodes);
            if (in.read() != -1 || first[0] != 1 || first[nodes] != nodes)
                throw new IOException("Invalid MD49 trie");
            for (int i = 0; i < nodes; i++) {
                int word = words[i];
                if (first[i] <= i || first[i] > first[i+1] || word < 0 || word >= VOCAB ||
                        word == 1 || word == 2 || (word >= BYTE && word < NORMAL))
                    throw new IOException("Corrupt MD49 trie");
            }
        }
    }

    private static int[] readInts(DataInputStream in, int n) throws IOException {
        int[] a = new int[n];
        for (int i = 0; i < n; i++) a[i] = in.readInt();
        return a;
    }

    private int child(int node, byte edge) {
        int lo = first[node], hi = first[node+1] - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            int diff = (labels[mid] & 255) - (edge & 255);
            if (diff == 0) return mid;
            if (diff > 0) hi = mid - 1;
            else lo = mid + 1;
        }
        return -1;
    }

    /** Look up the exact target-language symbol (for example "fr" or "<2fr>"). */
    public int id(String tag) {
        if (tag == null || tag.length() > 32) return -1;
        if (!tag.startsWith("<2")) tag = "<2" + tag + ">";
        int node = 0;
        for (byte edge : tag.getBytes(StandardCharsets.UTF_8)) {
            node = child(node, edge);
            if (node < 0) return -1;
        }
        int token = words[node];
        return token >= 4 && token <= 458 && token != 102 && token != 229 ? token : -1;
    }

    private static int width(int lead) {
        return lead < 128 ? 1 : lead < 224 ? 2 : lead < 240 ? 3 : 4;
    }

    /** No EOS. Encode the entire input including target prefix, e.g. "<2fr> Hello". */
    public int[] encode(String text) {
        if (text.isEmpty()) return new int[0];
        // The original model uses identity normalization, a dummy prefix, and
        // preserves spaces, including repeated and trailing spaces.
        byte[] bytes = ("▁" + text.replace(' ', '▁')).getBytes(StandardCharsets.UTF_8);
        int n = bytes.length;
        int[] previous = new int[n + 1], chosen = new int[n + 1];
        float[] best = new float[n + 1];
        Arrays.fill(best, Float.NEGATIVE_INFINITY);
        best[0] = 0;
        for (int pos = 0; pos < n; ) {
            int limit = pos + width(bytes[pos] & 255);
            boolean hasOne = false;
            int node = 0;
            for (int i = pos; i < n; i++) {
                node = child(node, bytes[i]);
                if (node < 0) break;
                int token = words[node];
                if (token == 0) continue;
                int end = i + 1;
                if (end == limit) hasOne = true;
                // User symbols use byte length. Compare in double and store
                // the accepted score as float, as in SentencePiece Unigram.
                double score = token < BYTE ? (end - pos) * maximum - 0.1 : scores[token];
                double candidate = best[pos] + score;
                if (candidate > best[end]) {
                    best[end] = (float) candidate;
                    previous[end] = pos;
                    chosen[end] = token;
                }
            }
            if (!hasOne && best[pos] + fallback > best[limit]) {
                best[limit] = best[pos] + fallback;
                previous[limit] = pos;
                chosen[limit] = 0;
            }
            pos = limit;
        }
        // At most one token per input byte, including byte fallback.
        int cursor = n + 1;
        for (int end = n; end > 0; ) {
            int start = previous[end], token = chosen[end];
            if (token == 0) {
                for (int i = end - 1; i >= start; i--) chosen[--cursor] = BYTE + (bytes[i] & 255);
            } else {
                chosen[--cursor] = token;
            }
            end = start;
        }
        return Arrays.copyOfRange(chosen, cursor, n + 1);
    }

    /** Decode contiguous byte pieces. Replace each invalid byte separately. */
    private static void appendBytes(StringBuilder result, int[] ids, int pos, int end) {
        while (pos < end) {
            int head = ids[pos] - BYTE;
            int size = width(head);
            boolean valid = (head < 128 || (head >= 194 && head <= 244)) && pos + size <= end;
            int point = size == 1 ? head : head & (127 >> size);
            for (int i = 1; i < size && valid; i++) {
                int b = ids[pos + i] - BYTE;
                valid = (b & 192) == 128;
                point = (point << 6) | (b & 63);
            }
            if (!valid || (size == 3 && point < 2048) || (size == 4 && point < 65536) ||
                    (point >= 0xd800 && point <= 0xdfff) || point > 0x10ffff) {
                result.append('\ufffd');
                pos++;
            } else {
                result.appendCodePoint(point);
                pos += size;
            }
        }
    }

    /** Raw SentencePiece decoding. Control IDs 1 and 2 are ignored. */
    public String decode(int[] ids) {
        StringBuilder result = new StringBuilder();
        boolean initial = true;
        for (int i = 0; i < ids.length; ) {
            int token = ids[i++];
            if (token < 0 || token >= VOCAB) throw new IllegalArgumentException("Bad MADLAD token id");
            if (token == 1 || token == 2) continue;
            if (token >= BYTE && token < NORMAL) {
                int start = i - 1;
                while (i < ids.length && ids[i] >= BYTE && ids[i] < NORMAL) i++;
                appendBytes(result, ids, start, i);
            } else if (token == 0) {
                result.append(" ⁇ ");
            } else {
                String piece = new String(strings, offsets[token], offsets[token+1] - offsets[token],
                        StandardCharsets.UTF_8);
                result.append(piece.replace('▁', ' '), initial && piece.startsWith("▁") ? 1 : 0, piece.length());
            }
            initial = false;
        }
        return result.toString();
    }
}
