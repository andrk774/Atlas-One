package ru.fraza.translate;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;

/** Host comparisons. Reads the vectors from test_mad49.py through stdin. */
public final class MadProbe49 {
    private static String raw(String encoded) {
        return new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8);
    }
    public static void main(String[] args) throws Exception {
        MadTokenizer49 tokenizer;
        try (FileInputStream in = new FileInputStream(args[0])) {
            tokenizer = new MadTokenizer49(in);
        }
        for (String bad : new String[]{null,"","<2ach>","Latn","<2RU>","translate","<s>","<2","<2nl"})
            if (tokenizer.id(bad) != -1) throw new AssertionError("False tag: " + bad);
        if (tokenizer.id("ru") != 118 || tokenizer.id("<2en>") != 38)
            throw new AssertionError("Invalid language symbol");
        try {
            tokenizer.decode(new int[]{256000});
            throw new AssertionError("Out-of-range output");
        } catch (IllegalArgumentException expected) {}
        BufferedReader input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        int count = 0, failed = 0;
        for (String line; (line = input.readLine()) != null; ) {
            String[] row = line.split("\t",-1);
            String text = raw(row[0]);
            String[] pieces = row[1].isEmpty() ? new String[0] : row[1].split(",");
            int[] ids = new int[pieces.length];
            for (int i = 0; i < ids.length; i++) ids[i] = Integer.parseInt(pieces[i]);
            String expected = raw(row[2]), decoded = tokenizer.decode(ids);
            int[] encoded = tokenizer.encode(text);
            count++;
            if ((!row[3].equals("D") && !Arrays.equals(ids,encoded)) || !decoded.equals(expected) ||
                    (row[3].equals("P") && tokenizer.id(text) != ids[1])) {
                if (failed++ < 8) System.err.println("Case " + count + ": " + text + " expected " +
                        Arrays.toString(ids) + ", got " + Arrays.toString(encoded) + " " + expected + " -- " + decoded);
            }
        }
        System.out.println("SentencePiece comparisons: " + count + ", mismatches: " + failed);
        if (failed != 0 || count < 5000) throw new AssertionError("Comparisons failed");
    }
}
