package ru.fraza.translate;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.text.BreakIterator;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * Offline NLLB-200 tokenizer. Tables are built from the pinned tokenizer.json
 * by build_tokenizer48.py. Thread safe after loading. No platform ML runtime.
 */
public final class Tokenizer48 {
    private static final int SIZE = 256204, FIRST_CHAR = 248059, LAST_CHAR = 256000;
    private static final int MASK = 256203, UNK = 3, ID_MASK = (1 << 18) - 1;
    private static final Pattern ADDED = Pattern.compile("[a-z]{3}_[A-Z][a-z]{3}|</?s>|<unk>|<pad>");
    private final int[] trie;
    private final byte[] replacements;
    private final byte[] pieces;
    private final int[] offsets = new int[SIZE + 1];
    private final int[] rows = new int[SIZE + 1];
    private final long[] pairs = new long[514098];
    private final long[] alphabet = new long[LAST_CHAR - FIRST_CHAR + 1];
    private final Map<String, Integer> tags = new HashMap<>();

    /** Consumes and closes the supplied stream. Use one tokenizer per model. */
    public Tokenizer48(InputStream data) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(
                new GZIPInputStream(data, 32768), 32768))) {
            if (in.readInt() != 0x4e4c4231) throw new IOException("NLLB tokenizer format");
            int size = in.readInt();
            if (size < 8 || size > 1_000_000) throw new IOException("NLLB normalization size");
            byte[] chars = new byte[size];
            in.readFully(chars);
            ByteBuffer map = ByteBuffer.wrap(chars).order(ByteOrder.LITTLE_ENDIAN);
            int bytes = map.getInt();
            if (bytes < 4 || bytes % 4 != 0 || bytes > map.remaining())
                throw new IOException("NLLB normalization table");
            trie = new int[bytes / 4];
            for (int i = 0; i < trie.length; i++) trie[i] = map.getInt();
            replacements = new byte[map.remaining()];
            map.get(replacements);
            for (int i = 0; i < SIZE; i++) offsets[i + 1] = offsets[i] + in.readUnsignedByte();
            if (offsets[SIZE] != 2311870) throw new IOException("NLLB vocabulary");
            pieces = new byte[offsets[SIZE]];
            in.readFully(pieces);
            for (int i = 0; i < SIZE; i++) rows[i + 1] = rows[i] + in.readUnsignedShort();
            if (rows[SIZE] != pairs.length) throw new IOException("NLLB merge index");
            for (int i = 0; i < pairs.length; i++) pairs[i] = in.readLong();
            if (in.read() != -1) throw new IOException("NLLB trailing data");
        }
        for (int i = FIRST_CHAR; i <= LAST_CHAR; i++)
            alphabet[i - FIRST_CHAR] = ((long) piece(i).codePointAt(0) << 18) | i;
        Arrays.sort(alphabet);
        for (int i = 0; i < 4; i++) tags.put(piece(i), i);
        for (int i = LAST_CHAR + 1; i < SIZE; i++) tags.put(piece(i), i);
    }

    private String piece(int i) {
        return new String(pieces, offsets[i], offsets[i + 1] - offsets[i], StandardCharsets.UTF_8);
    }

    /** Returns the exact language or special token ID, or -1 if unknown. */
    public int id(String tag) {
        Integer i = tags.get(tag);
        return i == null ? -1 : i;
    }

    /** Same as add_special_tokens=false. The caller supplies the language and EOS. */
    public int[] encode(String text) {
        Output out = new Output();
        Matcher added = ADDED.matcher(text);
        int start = 0;
        while (added.find()) {
            int token = id(added.group());
            if (token < 0) continue;
            encodeNormalized(text.substring(start, added.start()), out);
            out.add(token);
            start = added.end();
        }
        encodeNormalized(text.substring(start), out);
        return Arrays.copyOf(out.values, out.count);
    }

    private void encodeNormalized(String text, Output out) {
        String normalized = normalize(text);
        int start = 0;
        for (int mask; (mask = normalized.indexOf("<mask>", start)) >= 0; ) {
            int end = mask;
            while (end > start && Character.isWhitespace(normalized.charAt(end - 1))) end--;
            words(normalized, start, end, out);
            out.add(MASK);
            start = mask + 6;
        }
        words(normalized, start, normalized.length(), out);
    }

    /** Metaspace prepends ▁, splits before each space, and retains a trailing space. */
    private void words(String s, int start, int end, Output out) {
        if (start == end) return;
        if (s.charAt(start) == ' ') start++;
        while (true) {
            int stop = start;
            while (stop < end && s.charAt(stop) != ' ') stop++;
            word(s, start, stop, out);
            if (stop == end) break;
            start = stop + 1;
        }
    }

    private int symbol(int codepoint) {
        int lo = 0, hi = alphabet.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            long cp = alphabet[mid] >>> 18;
            if (cp == codepoint) return (int) alphabet[mid] & ID_MASK;
            if (cp < codepoint) lo = mid + 1;
            else hi = mid;
        }
        return UNK;
    }

    private static final class Output {
        int[] values = new int[32];
        int count;
        void add(int value) {
            if (count == values.length) values = Arrays.copyOf(values, count * 2);
            values[count++] = value;
        }
    }

    private static final class Merge implements Comparable<Merge> {
        final int index, left, right, rank, result;
        Merge(int index, int left, int right, long entry) {
            this.index = index;
            this.left = left;
            this.right = right;
            rank = (int) ((entry >>> 18) & 0x7ffff);
            result = (int) entry & ID_MASK;
        }
        @Override public int compareTo(Merge other) {
            return rank == other.rank ? Integer.compare(index, other.index)
                                      : Integer.compare(rank, other.rank);
        }
    }

    private void enqueue(PriorityQueue<Merge> pending, int index, int left, int right) {
        int lo = rows[left], hi = rows[left + 1];
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            long entry = pairs[mid], next = entry >>> 37;
            if (next == right) {
                pending.add(new Merge(index, left, right, entry));
                return;
            }
            if (next < right) lo = mid + 1;
            else hi = mid;
        }
    }

    // A linked sequence and a rank queue also handle scripts without spaces.
    // Recheck both token IDs to discard candidates invalidated by earlier merges.
    private void word(String s, int start, int end, Output out) {
        int[] tokens = new int[1 + end - start];
        tokens[0] = FIRST_CHAR; // ▁
        int n = 1;
        for (int pos = start; pos < end; ) {
            int cp = s.codePointAt(pos);
            pos += Character.charCount(cp);
            int id = symbol(cp);
            if (id != UNK || tokens[n - 1] != UNK) tokens[n++] = id;
        }
        int[] prev = new int[n], next = new int[n];
        PriorityQueue<Merge> pending = new PriorityQueue<>();
        for (int i = 0; i < n; i++) {
            prev[i] = i - 1;
            next[i] = i + 1;
            if (i + 1 < n) enqueue(pending, i, tokens[i], tokens[i + 1]);
        }
        while (!pending.isEmpty()) {
            Merge m = pending.remove();
            int i = m.index, j = next[i];
            if (tokens[i] != m.left || j >= n || tokens[j] != m.right) continue;
            tokens[i] = m.result;
            tokens[j] = -1;
            int a = prev[i], b = next[j];
            next[i] = b;
            if (a >= 0) enqueue(pending, a, tokens[a], tokens[i]);
            if (b < n) {
                prev[b] = i;
                enqueue(pending, i, tokens[i], tokens[b]);
            }
        }
        for (int i = 0; i < n; i = next[i]) out.add(tokens[i]);
    }

    private static int offset(int unit) {
        return (unit >>> 10) << ((unit & 512) >>> 6);
    }

    // The SentencePiece precompiled map is a Darts double-array trie.
    private boolean replace(byte[] input, int start, int end, ByteArrayOutputStream out) {
        int node = offset(trie[0]);
        for (int p = start; p < end; p++) {
            int b = input[p] & 255;
            node ^= b;
            int unit = trie[node];
            if ((unit & 0x800000ff) != b) return false;
            node ^= offset(unit);
            if ((unit & 256) != 0) {
                int index = trie[node] & 0x7fffffff;
                for (; replacements[index] != 0; index++) out.write(replacements[index]);
                return true;
            }
        }
        return false;
    }

    private String normalize(String text) {
        if (text.isEmpty()) return text;
        byte[] src = text.getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream buffer = new ByteArrayOutputStream(src.length);
        BreakIterator graphemes = BreakIterator.getCharacterInstance(Locale.ROOT);
        graphemes.setText(text);
        int pos = 0;
        for (int a = graphemes.first(), b; (b = graphemes.next()) != BreakIterator.DONE; a = b) {
            int start = pos;
            for (int i = a; i < b; ) {
                int cp = text.codePointAt(i);
                i += Character.charCount(cp);
                pos += cp < 128 || (cp >= 0xd800 && cp <= 0xdfff) ? 1
                        : cp < 2048 ? 2 : cp < 65536 ? 3 : 4;
            }
            // HF Precompiled normalizes a grapheme shorter than six UTF-8
            // bytes as a unit when mapped, otherwise one code point at a time.
            if (pos - start < 6 && replace(src, start, pos, buffer)) continue;
            while (start < pos) {
                int stop = start + 1;
                while (stop < pos && (src[stop] & 0xc0) == 0x80) stop++;
                if (!replace(src, start, stop, buffer)) buffer.write(src, start, stop - start);
                start = stop;
            }
        }
        String mapped = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        return mapped.replaceAll(" {2,}", " ");
    }

    /** HF skip_special_tokens=true. Only remove the first Metaspace prefix. */
    public String decode(int[] ids) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (int i : ids) {
            if (i >= 4 && i <= LAST_CHAR) out.write(pieces, offsets[i], offsets[i + 1] - offsets[i]);
        }
        String s = new String(out.toByteArray(), StandardCharsets.UTF_8);
        if (!s.isEmpty() && s.charAt(0) == '▁') s = s.substring(1);
        return s.replace('▁', ' ');
    }
}
