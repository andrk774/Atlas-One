#!/usr/bin/env python3
"""Cross-check the Android class against sentencepiece==0.2.1 (Python) and HF vocab.
Requires Java 11+ (javac and java on PATH). No downloads. Run with python3 tests/neural48/test_opus48.py INPUT TABLE_DIR
INPUT has the form used by make_opus48.py and additionally needs target.spm.
Repeat --direction to check a subset of the models.
"""
import argparse
import base64
import json
from pathlib import Path
import random
import subprocess
import tempfile

import sentencepiece as sp

DIRECTIONS = ('en-mul', 'mul-en', 'en-gaa', 'gaa-en', 'en-crs', 'crs-en',
              'en-bcl', 'bcl-en', 'bible', 'en-ru', 'ru-en')

JAVA = """
package ru.fraza.translate;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
public class Probe48 {
    public static void main(String[] args) throws Exception {
        Opus48 tok;
        try(InputStream is = new FileInputStream(args[0])) {
            tok = new Opus48(is);
        }
        for (String invalid : new String[]{null, "", "x", ">>abc", "abc<<", "zzz_Xxxx", "</s>"})
            if (tok.id(invalid) != -1) throw new AssertionError("Invalid tag");
        if (!tok.decode(new int[]{tok.unknown(),tok.eos(),2}).equals("\\ufffd")) throw new AssertionError("Unknown");
        try {
            tok.decode(new int[]{-1});
            throw new AssertionError("Negative token");
        } catch (IllegalArgumentException expected) {}
        BufferedReader in = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        for(String line; (line = in.readLine()) != null;) {
            String[] args2 = line.split("\\t", -1);
            String text = new String(Base64.getDecoder().decode(args2[1]), StandardCharsets.UTF_8);
            if (args2[0].equals("encode")) {
                System.out.println(Arrays.toString(tok.encode(text)));
            } else if (args2[0].equals("decode")) {
                int[] ids = Arrays.stream(text.split(",")).mapToInt(Integer::parseInt).toArray();
                System.out.println(Base64.getEncoder().encodeToString(tok.decode(ids).getBytes(StandardCharsets.UTF_8)));
            } else System.out.println(tok.id(text));
        }
    }
}
"""


def samples():
    yield from [
        "", " ", "  \t\n\r", "Unfamiliar words in a long, unfamiliar sentence.",
        "Книга начинается здесь, на новой странице.", "Дом находится у реки.",
        "𐀀😁🙃🙈🙋🏿\u200d♂️ 🏳️\u200d🌈", "𝕋𝕖𝕩𝕥. É e\u0301", "a\x00b",
        "仰觀宇宙之大，俯察品類之盛。", "Nijsgjirrich, net wier?", "Salve, amice.",
        "ʻOku ou fiefia ke feʻiloaki mo koe.", "Добрый день! Шупашкар.",
        "Kako ste danas?", "Dobrý dźeń!", "Ia ora na.", "Qaplaʼ",
        "Abaayo! Kamusta ka?", "Салам лийже!", "Bihan eo ar bed.",
        "1+1\u00a0=\u20092 ...\n𝐁𝐨𝐥𝐝", "감사", "   ¨\x1f˚", ">>abk<< hello",
        "Ехали мы, ехали " * 50, "The restaurant is closed. " * 80,
        "مرحبا بالعالم", "Ὀδυσσεύς", "ကမ္ဘာ", "ჭრელი", "こんにちは", "﹌\u200b\ufeff",
    ]
    # Cover controls, normalization expansions, combining marks and full-width text.
    for low, hi in [(0, 4096), (0x2000, 0x3400), (0xf900, 0x10000), (0x1d400, 0x1dc00)]:
        for i in range(low, hi, 64):
            yield ''.join(chr(j) for j in range(i, i + 64))
    randomizer = random.Random(470048)
    pool = " the THE quick brown fox!\u2581-.\n\tЁМосква, 𐀟⺌💙Ꭶ☃\u200b\u00a0\u00ad今天ﷺñæ☕"
    pool += ''.join(chr(i) for i in range(32, 512))
    for _ in range(512):
        yield ''.join(randomizer.choices(pool, k=randomizer.randrange(110)))


def b64(s):
    return base64.b64encode(s.encode()).decode()


def check(direction, root, tables, tmp):
    def path(name, pair=direction):
        p = root / pair / name
        return p if p.exists() else root / (pair+'-'+name)
    source = sp.SentencePieceProcessor(model_file=str(path('source.spm')))
    target_file = path('target.spm')
    if not target_file.exists() and direction in ('en-ru', 'ru-en'):
        # At the pinned revisions, each target.spm is the other source.spm.
        target_file = path('source.spm', 'ru-en' if direction == 'en-ru' else 'en-ru')
    target = sp.SentencePieceProcessor(model_file=str(target_file))
    vocab = json.loads(path('vocab.json').read_text())
    pad = vocab['<pad>']
    rows = []
    for tag, val in vocab.items():
        if tag.startswith('>>') and tag.endswith('<<'):
            rows += [('id', tag, val), ('id', tag[2:-2], val)]
    for sentence in samples():
        pieces = source.encode(sentence, out_type=str)
        rows.append(('encode', sentence, [vocab.get(p, vocab['<unk>']) for p in pieces]))
        target_pieces = target.encode(sentence, out_type=str)
        if not all(p in vocab and vocab[p] != vocab['<unk>'] for p in target_pieces):
            continue
        output = target.decode_pieces(target_pieces).replace('▁', ' ').strip()
        ids = [pad] + [vocab[p] for p in target_pieces] + [vocab['</s>'], 2, 3]
        rows.append(('decode', ','.join(map(str, ids)), b64(output)))
    probe = subprocess.run(['java', '-cp', str(tmp), 'ru.fraza.translate.Probe48',
                            str(tables / (direction+'.opus48'))], text=True, check=True,
                           input=''.join(op+'\t'+b64(x)+'\n' for op,x,_ in rows),
                           stdout=subprocess.PIPE)
    lines = probe.stdout.splitlines()
    assert len(lines) == len(rows)
    for (op, text, expected), out in zip(rows, lines):
        actual = out if op == 'decode' else json.loads(out)
        if actual != expected:
            raise AssertionError((direction, op, text, expected, actual))
    print(direction, len(rows), 'cases', {key:sum(op==key for op,_,_ in rows)
                                          for key in ('encode','decode','id')})


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('input', type=Path)
    parser.add_argument('tables', type=Path)
    parser.add_argument('--direction', action='append', choices=DIRECTIONS)
    args = parser.parse_args()
    with tempfile.TemporaryDirectory() as folder:
        tmp = Path(folder)
        java = tmp/'Probe48.java'
        java.write_text(JAVA)
        subprocess.run(['javac', '--release', '11', '-encoding', 'UTF-8', '-d', folder,
                        str(Path(__file__).resolve().parents[2]/'app/src/main/java/ru/fraza/translate/Opus48.java'), str(java)], check=True)
        for direction in args.direction or DIRECTIONS:
            check(direction, args.input, args.tables, tmp)

if __name__ == '__main__':
    main()
