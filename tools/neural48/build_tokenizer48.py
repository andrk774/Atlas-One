#!/usr/bin/env python3
"""Convert the official NLLB tokenizer.json into the Android BPE asset.

Obtain the input at build time only from
https://huggingface.co/facebook/nllb-200-distilled-600M/resolve/f8d333a098d19b4fd9a8b18f94170487ad3f821d/tokenizer.json
Usage: python3 build_tokenizer48.py tokenizer.json tokenizer48.bin
The model including the vocabulary is covered by CC-BY-NC-4.0.
"""
import argparse
import base64
import gzip
import hashlib
import json
from pathlib import Path
from struct import pack

EXPECTED = 'e316b82de11d0f951f370943b3c438311629547285129b0b81dadabd01bca665'
FIRST_CHAR, LAST_CHAR = 248059, 256000


def convert(src, dst):
    raw = src.read_bytes()
    if hashlib.sha256(raw).hexdigest() != EXPECTED:
        raise ValueError('Expected NLLB-200 distilled 600M tokenizer at revision f8d333a')
    data = json.loads(raw)
    model = data['model']
    vocab = model['vocab']
    tokens = sorted(vocab, key=vocab.get)
    assert [vocab[t] for t in tokens] == list(range(256204))
    assert all((len(t) == 1) == (FIRST_CHAR <= i <= LAST_CHAR) for i, t in enumerate(tokens))
    assert {t['id'] for t in data['added_tokens']} == set(range(4)) | set(range(256001, 256204))
    pieces = [t.encode('utf-8') for t in tokens]
    chars = base64.b64decode(data['normalizer']['normalizers'][0]['precompiled_charsmap'])
    # Group by the left token. Each row is sorted on the right token for binary search.
    # Preserve the exact HF rank even when several merges produce the same piece.
    rows = [[] for _ in tokens]
    for rank, operation in enumerate(model['merges']):
        left, right = operation.split(' ')
        rows[vocab[left]].append((vocab[right] << 37) | (rank << 18) | vocab[left + right])
    assert len(model['merges']) == 514098 < 1 << 19
    assert len(vocab) < 1 << 18
    with dst.open('wb') as target, gzip.GzipFile(filename='', mode='wb', fileobj=target,
                                                compresslevel=9, mtime=0) as out:
        out.write(b'NLB1')
        out.write(pack('>I', len(chars)))
        out.write(chars)
        out.write(bytes(map(len, pieces)))
        out.write(b''.join(pieces))
        out.write(pack('>%dH' % len(rows), *map(len, rows)))
        for row in rows:
            if row:
                out.write(pack('>%dQ' % len(row), *sorted(row)))
    print(dst, dst.stat().st_size, hashlib.sha256(dst.read_bytes()).hexdigest())


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('source', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    convert(args.source, args.output)
