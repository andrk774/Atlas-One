#!/usr/bin/env python3
"""Test MadTokenizer49 against sentencepiece 0.2.1, no downloads.

javac --release 11 -d classes MadTokenizer49.java MadProbe49.java
python3 test_mad49.py spiece.model --full | java -Xmx48m -cp classes ru.fraza.translate.MadProbe49 mad49.tok
"""
import base64
import random
import sys

import sentencepiece as spm


def b64(s):
    return base64.b64encode(s.encode()).decode()


def send(text, mode='T', ids=None):
    if ids is None:
        ids = processor.encode(text)
    print(b64(text), ','.join(map(str,ids)), b64(processor.decode(ids)), mode, sep='\t')


if __name__ == '__main__':
    processor = spm.SentencePieceProcessor(model_file=sys.argv[1])
    rng = random.Random(49)
    for tag in range(4,459):
        s = processor.IdToPiece(tag)
        assert processor.encode(s) == [805, tag]
        send(s,'P' if tag not in (102,229) else 'T')
        send(s + ' The children are reading a book in the garden.')
    for text in ['', '  ', '\0', 'x\t \r\n   12', 'Утром будет жарко.', '<2ru> Где был велосипед?',
                 '<2iu> ᐱᕈᖅᐸᓪᓕᐊᔪᑦ', 'u𒈮里', 'a▁b', '〈x〉⅜✈ ⚽', '#N/A', '<mask>',
                 'หลายภาษา', '👩🏾‍💻', '明天见。', 'Á', '𐀀𐀂𐀱', '<2ms_Arab>  \n abc  ']:
        send(text)
    for _ in range(1600):
        send(''.join(processor.IdToPiece(rng.randrange(805,256000)) for _ in range(rng.randrange(1,15))))
    for _ in range(1400):
        send(''.join(chr(rng.choice([rng.randrange(0,0xd800), rng.randrange(0xe000,0x110000)])) for _ in range(rng.randrange(1,15))))
    for _ in range(1100):
        send('', 'D', [rng.choice([rng.randrange(549,805),rng.randrange(0,4),rng.randrange(805,256000)]) for _ in range(15)])
    if '--full' in sys.argv:
        for idx in range(256000):
            send(processor.IdToPiece(idx))
        for idx in range(0, 0x110000, 32):
            if idx < 0xd800 or idx > 0xdfff:
                send(''.join(chr(c) for c in range(idx, idx+32)))
