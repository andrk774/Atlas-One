#!/usr/bin/env python3
"""Generate UTF-8 vectors with Hugging Face tokenizers==0.22.2, for Tokenizer48Test.java.

javac --release 11 -d /tmp/tok48 app/src/main/java/ru/fraza/translate/Tokenizer48.java tests/neural48/Tokenizer48Test.java
python3 tests/neural48/test_tokenizer48.py tokenizer.json --vocab --unicode | java -cp /tmp/tok48 ru.fraza.translate.Tokenizer48Test app/src/main/assets/neural48/tokenizer48.bin
"""
from base64 import b64encode
import json
import random
import sys
from tokenizers import Tokenizer


def base(text):
    return b64encode(text.encode('utf-8')).decode('ascii')


def sentences(vocab):
    yield from [
        '', '  ', 'Hello world!', 'Привет, мир! Куда отправится поезд завтра в 14:35?',
        'Как я могу добраться до вокзала?', '  hello   world  ', 'abc\r\n\t42\n',
        'Hello   world  ', '🌟a🌟b👾', '🐱🐱🐱🐱', '👩‍⚕️', 'a\x00\x01b',
        'aaa▁▁bbb  русский язык', 'é é à ỡ ℉ ½ ① ＡＢＣ', 'foo</s>bar', 'A <mask> B',
        'a <unk>bb', 'aeng_Latnb', '0011223344', 'بِسْمِ اللهِ الرَّحْمٰنِ الرَّحِيْمِ',
        '世界你好！明天会下雨吗？', '繁體中文與简体中文', '日本語の文章です。', '안녕하세요 가',
        'Tiếng Việt là một ngôn ngữ tuyệt vời.', 'हिन्दी में नमस्ते, आप कैसे हैं?',
        'ماڻهو', 'ខ្មែរ', 'ไทยภาษา', 'זוהי בדיקה', 'Сьогодні чудова погода.',
        'መልካም ቀን', 'Kāds šodien laiks?', 'Salam! Siz necəsiniz?', '¿Cómo va el día?',
        'क्योंकि मुझे प्यार है', 'ß Ø Œ ﬁ ﬀ xᵃ ㎏', '₪ １２．５万', 'abc\u200bdef',
        'a\u0301\u0327', 'éé\n\n㈱', '𓂀 𤭢 𐐀', 'https://example.org?q=42&foo=bar',
    ]
    rng = random.Random(48)
    parts = [s for s, idx in sorted(vocab.items()) if 4 <= idx <= 256000]
    for _ in range(2000):
        yield ''.join(rng.choices(parts, k=rng.randint(1, 20))).replace('▁', ' ')
    chars = [s for s, idx in sorted(vocab.items()) if 248059 <= idx <= 256000]
    for _ in range(1000):
        yield ''.join(rng.choices(chars, k=rng.randint(1, 35)))


def vector(tokenizer, text, special=None):
    ids = tokenizer.encode(text, add_special_tokens=False).ids
    row = [base(text), ','.join(map(str, ids)), base(tokenizer.decode(ids))]
    if special is not None:
        row.append(str(special))
    print('\t'.join(row))


if __name__ == '__main__':
    tok = Tokenizer.from_file(sys.argv[1])
    with open(sys.argv[1], encoding='utf-8') as source:
        added = json.load(source)['added_tokens']
    for entry in added:
        vector(tok, entry['content'], entry['id'])
    for text in sentences(tok.get_vocab()):
        vector(tok, text)
    if '--unicode' in sys.argv:
        for start in range(0, 0x30000, 16):
            if not 0xd800 <= start <= 0xdfff:
                vector(tok, ''.join(chr(cp) for cp in range(start, start + 16)))
        for cp in range(32, 0x260):
            for mark in ('\u0301', '\u0302\u0300', '\u031b\u0303', '\u200d'):
                vector(tok, chr(cp) + mark)
    if '--vocab' in sys.argv:
        for word, idx in sorted(tok.get_vocab().items(), key=lambda pair: pair[1]):
            if 4 <= idx <= 256000:
                vector(tok, word.replace('▁', ' '))
