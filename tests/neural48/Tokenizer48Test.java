package ru.fraza.translate;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;

/** Host-side golden tests. Input rows are produced by test_tokenizer48.py. */
public final class Tokenizer48Test {
    private static String unbase(String s) {
        return new String(Base64.getDecoder().decode(s), StandardCharsets.UTF_8);
    }
    public static void main(String[] args) throws Exception {
        Tokenizer48 tok = new Tokenizer48(new FileInputStream(args[0]));
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        int cases = 0, mismatches = 0;
        for (String line; (line = in.readLine()) != null; ) {
            String[] row = line.split("\t", -1);
            String text = unbase(row[0]);
            int[] expected = row[1].isEmpty() ? new int[0]
                    : Arrays.stream(row[1].split(",")).mapToInt(Integer::parseInt).toArray();
            String decoded = unbase(row[2]);
            int[] actual = tok.encode(text);
            if (!Arrays.equals(expected, actual) || !decoded.equals(tok.decode(expected))
                    || (row.length == 4 && tok.id(text) != Integer.parseInt(row[3]))) {
                if (mismatches++ < 12)
                    System.err.println("Input " + row[0] + " expected " + row[1] + " got "
                            + Arrays.toString(actual) + " decoded [" + tok.decode(expected) + "]");
            }
            cases++;
        }
        if (cases == 0 || mismatches != 0) throw new AssertionError(mismatches + " mismatches in " + cases);
        if (tok.id("abc_Xxxx") != -1 || !tok.decode(new int[]{256047,94124,15697,248203,2}).equals("Hello world!"))
            throw new AssertionError("Unknown tag / special tokens");
        String longText = "世界".repeat(10000);
        if (!tok.decode(tok.encode(longText)).equals(longText)) throw new AssertionError("Long text");
        System.out.println(cases + " matching HF encode/decode cases plus special IDs and long text.");
    }
}
