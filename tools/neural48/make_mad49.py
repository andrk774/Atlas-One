#!/usr/bin/env python3
"""Build the Android MADLAD SentencePiece Unigram table using Python's standard library.

Usage: python3 make_mad49.py spiece.model mad49.tok
Input: https://huggingface.co/google/madlad400-3b-mt/resolve/main/spiece.model
MADLAD-400, Google, Apache-2.0. This converter preserves the original vocabulary IDs,
normalization settings, Unigram probabilities, language prefixes and byte pieces.
"""
import argparse
import gzip
import hashlib
from pathlib import Path
from struct import pack, unpack

CHECKPOINT = 'ef11ac9a22c7503492f56d48dce53be20e339b63605983e9f27d2cd0e0f3922c'


def varint(data, pos):
    result = 0
    for shift in range(0, 70, 7):
        byte = data[pos]
        pos += 1
        result |= (byte & 127) << shift
        if byte < 128:
            return result, pos
    raise ValueError('Invalid protobuf varint')


def fields(data):
    pos = 0
    while pos < len(data):
        key, pos = varint(data, pos)
        wire = key & 7
        if wire == 0:
            value, pos = varint(data, pos)
        else:
            if wire == 2:
                size, pos = varint(data, pos)
            else:
                size = {1: 8, 5: 4}[wire]
            value = data[pos:pos + size]
            pos += size
        yield key >> 3, value


def vocabulary(src):
    raw = src.read_bytes()
    if hashlib.sha256(raw).hexdigest() != CHECKPOINT:
        raise ValueError('Wrong spiece.model. Expected SHA-256 '+CHECKPOINT)
    pieces, scores, types = [], [], []
    for tag, sub in fields(raw):
        if tag == 1:
            entry = dict(fields(sub))
            pieces.append(entry[1])
            scores.append(unpack('<f', entry[2])[0])
            types.append(entry.get(3, 1))
        elif tag == 2:
            trainer = dict(fields(sub))
            assert trainer[3] == 1 and trainer[35] == 1
        elif tag == 3:
            norm = dict(fields(sub))
            assert norm[1] == b'identity' and not norm[2]
            assert norm[3] == 1 and norm[4] == 0 and norm.get(5, 1) == 1
    assert types == [2, 3, 3] + [4]*546 + [6]*256 + [1]*255195
    assert pieces[:4] == [b'<unk>', b'<s>', b'</s>', b'\n']
    assert pieces[549:805] == [f'<0x{i:02X}>'.encode() for i in range(256)]
    assert pieces[805].decode() == '▁' and max(scores[805:]) < 0
    return pieces, scores, types


def build(src, dst):
    pieces, scores, types = vocabulary(src)
    # BFS, sorted byte edges. Children of node n occupy first[n]..first[n+1]-1.
    trie = {}
    for token, piece in enumerate(pieces):
        if types[token] not in (1, 4):
            continue
        node = trie
        for c in piece:
            node = node.setdefault(c, {})
        node[-1] = token
    queue = [trie]
    edges = bytearray([0])
    first, ids = [], []
    for node in queue:
        first.append(len(queue))
        ids.append(node.get(-1, 0))
        for c in sorted(node):
            if c != -1:
                edges.append(c)
                queue.append(node[c])
    first.append(len(queue))
    offsets = [0]
    for piece in pieces:
        offsets.append(offsets[-1]+len(piece))
    blob = bytearray(b'MD49')

    def values(fmt, data):
        blob.extend(pack('>'+str(len(data))+fmt, *data))

    values('I', [len(queue), offsets[-1]])
    values('I', offsets)
    blob.extend(b''.join(pieces))
    values('f', scores)
    values('I', first)
    blob.extend(edges)
    values('I', ids)
    with dst.open('wb') as f, gzip.GzipFile(fileobj=f, mode='wb', filename='', mtime=0, compresslevel=6) as out:
        out.write(blob)
    print('nodes', len(queue), 'strings', offsets[-1], 'raw', len(blob), 'packed', dst.stat().st_size)
    print(hashlib.sha256(dst.read_bytes()).hexdigest(), dst.name)


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument('source', type=Path)
    cli.add_argument('destination', type=Path)
    opts = cli.parse_args()
    build(opts.source, opts.destination)
