#!/usr/bin/env python3
"""Build compact Android tables from Helsinki-NLP/opus-mt-* (Apache 2.0).

Place source.spm and vocab.json in INPUT/<direction>/ or prefix the
filenames with <direction>-. Use "bible" for opus-mt-tc-bible-big-mul-mul.
Run python3 make_opus48.py INPUT OUTPUT. Optional --direction can be repeated.
Generation uses only the Python standard library. No network access.
"""
import argparse
import gzip
import hashlib
import json
from pathlib import Path
import struct

FILES = {
    'ru-en': ('745998e51ba5b058e38b7ac7765c25c43ed5c1c39cc92b27163b9b2e323c9d7c',
              '33e95da3be3fa3b50169c4c46693ba2f29fbf4cb29d99044bd07d72d181fa1e9'),
    'en-ru': ('16bebef1389a0b8ab452772c4e35b9e605e5713f8ac7baa71ca701394eaa086d',
              '33e95da3be3fa3b50169c4c46693ba2f29fbf4cb29d99044bd07d72d181fa1e9'),
    'en-bcl': ('af7d492e0d0dd93a7a3710dd86a8cce9dac03b0769e50317865659e70eaa13b3',
               '54173be6b03f428f18a45a5a65b42b5d80539c7a8a750a5eff130c657c0957ff'),
    'bcl-en': ('7cab8bbc3b716a95ed8099cf5e9db23cbc1d126dffed65092c11161f11f99f07',
               '54173be6b03f428f18a45a5a65b42b5d80539c7a8a750a5eff130c657c0957ff'),
    'bible': ('4fcc8ca830e320086a44a4e9a1e611e1de4ac6e229fdd8fde8aaf5651c6fbdec',
              '172d0889c157eddeb2b6f79bdbafd93b243da4e9354e0572e2447a80dd49de48'),
    'en-gaa': ('aa5d12ef17992efd6048f2afa52ef8d5b069d28f47a724bae58a02fd07b6b405',
               '068c0e6c65bcbb4b9aba3e61e2d300b1fb068adc0d8160f54464c3f52de5787e'),
    'gaa-en': ('4cc778ad8e060cec91de3c313f3715ec630b193bfdbee69532b22788456be039',
               '068c0e6c65bcbb4b9aba3e61e2d300b1fb068adc0d8160f54464c3f52de5787e'),
    'en-crs': ('f2b96cf51fa47e405a0d04f30eb511f3942770330be6d1941dc9fc04bb3650c1',
               '6736b30a8dcdf62f653c7d59f578cf33b9fae2c6f5140d34d5f4616f6113b17a'),
    'crs-en': ('31732183f0ca3f7b6f80628f189f56ccbc7571513e479c5ee37cbd178c7cb34c',
               '6736b30a8dcdf62f653c7d59f578cf33b9fae2c6f5140d34d5f4616f6113b17a'),
    'en-mul': ('9129bf81ef9d5fcc1797ea3061e789dc5f9e5602786b0490238d207d4219e0f5',
               '430864f6ef403ad2d660fc4e1a571047631fb6d71d3c79b5aff184a281c68c63'),
    'mul-en': ('c4a99ea3602b29fbf901ade8b93a45efa3d7c64eab8fc5fa812383efa327a87d',
               '6f223b108c7ea7622561eb943a09ffd2329f493387bf12ab0e3aa341d355f837')
}


def read_file(root, direction, filename, digest):
    p = root / direction / filename
    if not p.is_file():
        p = root / (direction + '-' + filename)
    data = p.read_bytes()
    if hashlib.sha256(data).hexdigest() != digest:
        raise ValueError(f'Unexpected SHA-256 for {p}')
    return data


def varint(data, start):
    result = 0
    for shift in range(0, 70, 7):
        value = data[start]
        start += 1
        result |= (value & 127) << shift
        if value < 128:
            return result, start
    raise ValueError('Invalid protobuf varint')


def fields(data):
    # SentencePiece ModelProto, including the embedded normalization map.
    pos = 0
    while pos < len(data):
        tag, pos = varint(data, pos)
        wire = tag & 7
        if wire == 0:
            value, pos = varint(data, pos)
        else:
            if wire == 2:
                size, pos = varint(data, pos)
            else:
                size = {1: 8, 5: 4}[wire]
            value = data[pos:pos + size]
            pos += size
        yield tag >> 3, value


def model(data):
    pieces = {}
    for tag, sub in fields(data):
        if tag == 1:
            piece = dict(fields(sub))
            if piece.get(3, 1) == 1:  # NORMAL only, no special IDs in user input
                score, = struct.unpack('<f', piece[2])
                if score >= 0:
                    raise ValueError('Expected negative log probabilities')
                pieces[piece[1]] = score
        elif tag == 2:
            if dict(fields(sub)).get(3, 1) != 1:
                raise ValueError('Requires SentencePiece Unigram')
        elif tag == 3:
            spec = dict(fields(sub))
            if spec[1] != b'nmt_nfkc' or not all(spec.get(i, 1) for i in (3, 4, 5)):
                raise ValueError('Unexpected SentencePiece normalization')
            norm = spec[2]
    return pieces, norm


def table(folder, direction):
    sp_hash, vocab_hash = FILES[direction]
    pieces, norm = model(read_file(folder, direction, 'source.spm', sp_hash))
    vocab = json.loads(read_file(folder, direction, 'vocab.json', vocab_hash))
    enc = {k.encode(): value for k, value in vocab.items()}
    lexicon = sorted(enc, key=enc.get)
    if direction == 'bible':
        controls = {b'</s>': 524, b'<s>': 782, b'<unk>': 783, b'<pad>': 69666}
        controls.update({f'<0x{byte:02X}>'.encode(): 525 + byte for byte in range(256)})
        if not all(enc[k] == v for k, v in controls.items()) or not pieces.keys() <= enc.keys():
            raise ValueError('Unexpected OPUS Bible controls')
    elif lexicon[:2] != [b'</s>', b'<unk>'] or lexicon[-1] != b'<pad>':
        raise ValueError('Unexpected special IDs')
    # Insert all vocabulary strings for lookup, including language tags.
    # Only entries with a negative score are usable as source segments.
    trie = {}
    for key in enc.keys() | pieces.keys():
        branch = trie
        for char in key:
            branch = branch.setdefault(char, {})
    nodes = [(b'', trie)]
    first, label, ids, score = [], bytearray(), [], []
    for key, children in nodes:
        first.append(len(nodes))
        label.extend(key[-1:] or b'\x00')
        ids.append(enc.get(key, enc[b'<unk>']))
        score.append(pieces.get(key, 0))
        for char in sorted(children):
            nodes.append((key + bytes([char]), children[char]))
    first.append(len(nodes))
    raw = bytearray(b'OP48')

    def block(kind, values):
        raw.extend(struct.pack('>' + str(len(values)) + kind, *values))

    # The normalization map contains the SentencePiece double-array trie
    # followed by zero-terminated UTF-8 replacements.
    size, = struct.unpack_from('<I', norm)
    replacements = norm[4 + size:]
    block('I', [size // 4, len(replacements)])
    block('I', struct.unpack_from('<%dI' % (size // 4), norm, 4))
    raw.extend(replacements)
    block('I', [len(lexicon)])
    cursor = [0]
    for key in lexicon:
        cursor.append(cursor[-1] + len(key))
    block('I', cursor)
    raw.extend(b''.join(lexicon))
    block('I', [len(nodes)])
    block('I', first)
    raw.extend(label)
    block('I', ids)
    block('f', score)
    block('f', [min(pieces.values()) - 10.0])
    return raw


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('input', type=Path)
    parser.add_argument('output', type=Path)
    parser.add_argument('--direction', action='append', choices=sorted(FILES))
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    for direction in args.direction or FILES:
        content = table(args.input, direction)
        path = args.output / (direction + '.opus48')
        with path.open('wb') as out:
            with gzip.GzipFile(fileobj=out, mode='wb', filename='', mtime=0, compresslevel=6) as sink:
                sink.write(content)
        print(path, 'memory', len(content), 'packed', path.stat().st_size)


if __name__ == '__main__':
    main()
