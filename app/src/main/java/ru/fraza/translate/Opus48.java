package ru.fraza.translate;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.zip.GZIPInputStream;

/** Immutable Marian tokenizer for the pinned OPUS-MT models in make_opus48.py. */
public final class Opus48 {
    private final int unknown, eos;
    private final boolean byteFallback;
    private static final byte[] SPACE = "▁".getBytes(StandardCharsets.UTF_8);
    private final int[] norm, offsets, first, words;
    private final byte[] replacements, strings, labels;
    private final float[] scores;
    private final float fallback;

    /** Reads one complete .opus48 table. Ownership of the input stays with the caller. */
    public Opus48(InputStream data) throws IOException {
        InputStream source = new FilterInputStream(data) {
            @Override public void close() { /* caller owns the stream */ }
        };
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                new GZIPInputStream(source, 16384), 32768))) {
            if (in.readInt() != 0x4f503438) throw new IOException("Invalid OP48 table");
            int cells = bounded(in.readInt(), 50000);
            int length = bounded(in.readInt(), 100000);
            norm = readInts(in, cells);
            replacements = new byte[length];
            in.readFully(replacements);
            int size = in.readInt();
            if (size != 64110 && size != 64172 && size != 57186 && size != 43620
                    && size != 62518 && size != 69667 && size != 58455 && size != 65001) throw new IOException("Invalid Marian vocabulary");
            byteFallback = size == 69667;
            unknown = byteFallback ? 783 : 1;
            eos = byteFallback ? 524 : 0;
            offsets = readInts(in, size + 1);
            strings = new byte[bounded(offsets[size], 1000000)];
            in.readFully(strings);
            int nodes = bounded(in.readInt(), 250000);
            first = readInts(in, nodes + 1);
            labels = new byte[nodes];
            in.readFully(labels);
            words = readInts(in, nodes);
            scores = new float[nodes];
            for (int i = 0; i < nodes; i++) scores[i] = in.readFloat();
            fallback = in.readFloat();
            if (in.read() != -1 || first[0] != 1 || first[nodes] != nodes || offsets[0] != 0
                    || !(fallback < 0)) throw new IOException("Damaged OP48 table");
            for (int i = 0; i < nodes; i++) {
                if (first[i] > first[i + 1] || words[i] < 0 || words[i] >= size)
                    throw new IOException("Invalid OP48 trie");
            }
            for (int i = 0; i < size; i++) {
                if (offsets[i] > offsets[i + 1]) throw new IOException("Invalid OP48 vocabulary");
            }
        }
    }

    int vocabulary(){return offsets.length-1;}
    int eos(){return eos;}
    int unknown(){return unknown;}

    private static int bounded(int size, int max) throws IOException {
        if (size <= 0 || size > max) throw new IOException("Invalid OP48 size");
        return size;
    }

    private static int[] readInts(DataInputStream in, int n) throws IOException {
        int[] values = new int[n];
        for (int i = 0; i < n; i++) values[i] = in.readInt();
        return values;
    }

    private int child(int node, byte symbol) {
        int lo = first[node], hi = first[node + 1] - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            int diff = (labels[mid] & 255) - (symbol & 255);
            if (diff == 0) return mid;
            if (diff > 0) hi = mid - 1;
            else lo = mid + 1;
        }
        return -1;
    }

    private int lookup(byte[] key, int start, int end) {
        int node = 0;
        for (int i = start; i < end; i++) {
            node = child(node, key[i]);
            if (node < 0) return unknown;
        }
        return words[node];
    }

    /** Returns a confirmed decoder-language prefix id, or -1 for unavailable tags. */
    public int id(String tag) {
        if (tag == null || tag.length() > 36) return -1;
        if (tag.startsWith(">>") && tag.endsWith("<<")) tag = tag.substring(2, tag.length() - 2);
        if (!tag.matches("[a-z]{2,3}(_[A-Z][a-z]{3}|_[A-Za-z]{2})?")) return -1;
        byte[] key = (">>" + tag + "<<").getBytes(StandardCharsets.UTF_8);
        int value = lookup(key, 0, key.length);
        return value == unknown ? -1 : value;
    }

    // Offset encoding used by the double-array trie in SentencePiece's precompiled nmt_nfkc.
    private static int jump(int cell) {
        return (cell >>> 10) << ((cell & 512) == 0 ? 0 : 8);
    }

    private static int width(byte head) {
        int c = head & 255;
        return c < 128 ? 1 : c < 224 ? 2 : c < 240 ? 3 : 4;
    }

    /** Apply the model's exact character mappings, then compact and escape whitespace. */
    private byte[] normalize(String text) {
        byte[] src = text.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream out = new ByteArrayOutputStream(src.length + 3);
        boolean pendingSpace = true;
        for (int pos = 0; pos < src.length; ) {
            int index = jump(norm[0]);
            int next = pos + width(src[pos]), offset = -1;
            for (int j = pos; j < src.length; j++) {
                int key = src[j] & 255;
                index ^= key;
                int cell = norm[index];
                if ((cell & 0x800000ff) != key) break;
                index ^= jump(cell);
                if ((cell & 256) != 0) {
                    offset = norm[index] & 0x7fffffff;
                    next = j + 1;
                }
            }
            byte[] chars = offset == -1 ? src : replacements;
            int begin = offset == -1 ? pos : offset, end = next;
            if (offset >= 0) {
                end = offset;
                while (chars[end] != 0) end++;
            }
            for (int i = begin; i < end; i++) {
                if (chars[i] == ' ') {
                    pendingSpace = true;
                } else {
                    if (pendingSpace) out.write(SPACE, 0, SPACE.length);
                    pendingSpace = false;
                    out.write(chars[i]);
                }
            }
            pos = next;
        }
        return out.toByteArray();
    }

    /** No language prefix, padding or EOS. Bible uses byte fallback, other models use the unknown token. */
    public int[] encode(String text) {
        byte[] bytes = normalize(text);
        int n = bytes.length;
        if (n == 0) return new int[0];
        int[] previous = new int[n + 1], chosen = new int[n + 1];
        float[] best = new float[n + 1];
        Arrays.fill(best, Float.NEGATIVE_INFINITY);
        best[0] = 0;
        for (int pos = 0; pos < n; ) {
            int limit = pos + width(bytes[pos]);
            boolean hasOne = false;
            int node = 0;
            for (int i = pos; i < n; i++) {
                node = child(node, bytes[i]);
                if (node < 0) break;
                if (scores[node] == 0) continue;
                int end = i + 1;
                if (end == limit) hasOne = true;
                // SentencePiece compares candidate in double precision, then stores float.
                double candidate = (double) best[pos] + scores[node];
                if (candidate > best[end]) {
                    best[end] = (float) candidate;
                    chosen[end] = words[node];
                    previous[end] = pos;
                }
            }
            if (!hasOne && best[pos] + fallback > best[limit]) {
                best[limit] = best[pos] + fallback;
                chosen[limit] = -1;
                previous[limit] = pos;
            }
            pos = limit;
        }
        // SentencePiece groups adjacent unknown code points into a literal
        // piece. Marian then maps this string through the joint vocabulary.
        int count = 0;
        for (int end = n; end > 0; ) {
            int pos = previous[end], value = chosen[end];
            if (value < 0 && byteFallback) {
                // A literal byte piece occupies one output slot per byte.
                // Iterate backwards because the Viterbi path is reconstructed in reverse.
                for (int j = end - 1; j >= pos; j--) chosen[n - count++] = 525 + (bytes[j] & 255);
                end = pos;
                continue;
            }
            if (value < 0) {
                while (pos > 0 && chosen[pos] < 0) pos = previous[pos];
                value = lookup(bytes, pos, end);
            }
            // Reuse the already-consumed tail of chosen for the result.
            chosen[n - count++] = value;
            end = pos;
        }
        return Arrays.copyOfRange(chosen, n + 1 - count, n + 1);
    }

    private static boolean edgeSpace(char c) {
        return c == 0x85 || Character.isWhitespace(c) || Character.isSpaceChar(c);
    }

    /** Decode vocabulary ids. U+FFFD reports unknown output rather than silently dropping it. */
    public String decode(int[] ids) {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        for (int value : ids) {
            if (value == eos) break;
            if (value == offsets.length - 2 || (byteFallback && value == 782)) continue;
            if (value < 0 || value >= offsets.length - 1)
                throw new IllegalArgumentException("Bad OPUS token id");
            if (value == unknown) {
                result.write(0xef);
                result.write(0xbf);
                result.write(0xbd);
            } else if (byteFallback && value >= 525 && value <= 780) {
                result.write(value - 525);
            } else {
                result.write(strings, offsets[value], offsets[value + 1] - offsets[value]);
            }
        }
        String text = new String(result.toByteArray(), StandardCharsets.UTF_8).replace('▁', ' ');
        if (!byteFallback) return text.trim();
        int start = 0, end = text.length();
        while (start < end && edgeSpace(text.charAt(start))) start++;
        while (end > start && edgeSpace(text.charAt(end - 1))) end--;
        return text.substring(start, end);
    }
}
