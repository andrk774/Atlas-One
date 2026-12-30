#!/usr/bin/env python3
"""Pack Meta NLLB-200 distilled 600M (CC BY-NC 4.0) or Helsinki-NLP OPUS (Apache 2.0) into Atlas One's ATLAS048 format.

Requires Python 3.11+ and NumPy. Use only the original Hugging Face LFS object:
https://huggingface.co/facebook/nllb-200-distilled-600M/resolve/f8d333a098d19b4fd9a8b18f94170487ad3f821d/pytorch_model.bin
https://huggingface.co/Helsinki-NLP/opus-mt-en-mul/resolve/726538fe4eb42fe49a0b6667f7e768cd632e85a0/pytorch_model.bin
https://huggingface.co/Helsinki-NLP/opus-mt-mul-en/resolve/8a9213036b505e535cd68b38897c9f7c07d91ddf/pytorch_model.bin
https://huggingface.co/Helsinki-NLP/opus-mt-en-gaa/resolve/a272cfd9e1f2ca87d8fcb0b02ee46a95821fa053/pytorch_model.bin
https://huggingface.co/Helsinki-NLP/opus-mt-gaa-en/resolve/d60c36e7dad1867891362f9176d9ef721ca2d963/pytorch_model.bin
https://huggingface.co/Helsinki-NLP/opus-mt-en-crs/resolve/9aee295af635bf4e8683963a52f9c68fbb2d32e0/pytorch_model.bin
https://huggingface.co/Helsinki-NLP/opus-mt-crs-en/resolve/5040a8b736b402b8b6c5824fee2203c4b8c80e17/pytorch_model.bin
https://huggingface.co/Helsinki-NLP/opus-mt-tc-bible-big-mul-mul/resolve/4bfe9d1f5066c0fcd17b49c2f864432cbd322ed7/model.safetensors
https://huggingface.co/Helsinki-NLP/opus-mt-en-bcl/resolve/5fc7dcaa41326f602ad7256291e3dfaa2a756718/pytorch_model.bin
https://huggingface.co/Helsinki-NLP/opus-mt-bcl-en/resolve/54849572652e84453067efaf40bf2d27865ad350/pytorch_model.bin
https://huggingface.co/Helsinki-NLP/opus-mt-en-ru/resolve/38dc7d959c73074ee92f9e31a44ae8f942563679/pytorch_model.bin
https://huggingface.co/Helsinki-NLP/opus-mt-ru-en/resolve/cb05b7a31ef3a716041e549371619e49c59de016/pytorch_model.bin
Checks SHA-256 before reading the tensor index. No torch or network access.
"""
import argparse
from collections import OrderedDict
from contextlib import contextmanager
import hashlib
import io
import json
from pathlib import Path
import pickle
import struct
import tempfile
import zipfile

import numpy as np


CHECKPOINT_SHA256 = 'c266c2cfd19758b6d09c1fc31ecdf1e485509035f6b51dfe84f1ada83eefcc42'
BIBLE_SHA256 = '55028ce2170200f7139cacf430ff5b6c5051951625c94cd98dc53267671ddb9f'
MARIAN_VOCABS = {
    '535450eb5613f3cc912f9ca3e54cfef6c14d201b319c24a88faf776a65538b5d': 62518,  # ru-en
    'd15fa58c6bc3efd3629c1b6b86d9aa6d15d2751a4620aa4cdd7eed7b5cbe583b': 62518,  # en-ru
    'b7d0589b00fb32025948af833778fbbfc6d069683fed3e43c4a4f4f192bd77a0': 64110,
    '33ff438ec37160a105f0700819a5b78a07918e1913fc2f249184b1f46a248e4e': 64172,
    'cd4e0adc4f16ad1971ae5936038bcbf0d27ef29585aa46f3723b311dbbb4fead': 57186,  # en-gaa
    '097070d19d7d0ae535278bd7f80486472342db5cacc920030828a69ca902f1e4': 57186,  # gaa-en
    '16743ee563b9c9dd821eecdca15749e1d7cd7cea160936e7d5154868870acbf8': 43620,  # en-crs
    'cf307f14697013dd5a67ccf2ce304e726ec0de584c447a63913b05694a681ec8': 43620,  # crs-en
    '3ed444f32c2bf21d934377a78aadad9d8b7e545e31ffbfbb64bb249815b57c81': 58455,  # en-bcl
    'f3ad971d7ccbae35ec79b453f7771e26dd58304512c7c4881141ee2daebc1571': 58455,  # bcl-en
}
MAGIC = b'ATLAS048'
HEADER = struct.Struct('<128sII')
EMBEDDING = 'model.shared.weight'
TIED = ('model.encoder.embed_tokens.weight', 'model.decoder.embed_tokens.weight', 'lm_head.weight')


def tensor(storage, offset, shape, stride, requires_grad, hooks):
    if len(shape) not in (1, 2) or tuple(stride) != ((1,) if len(shape) == 1 else (shape[1], 1)):
        raise ValueError('Unexpected tensor layout')
    return storage, offset, tuple(shape)


class Index(pickle.Unpickler):
    """Build tensor descriptors only. Forbid dynamic classes and imports."""
    def find_class(self, module, name):
        allow = {('collections', 'OrderedDict'): OrderedDict,
                 ('torch', 'FloatStorage'): 'f32',
                 ('torch._utils', '_rebuild_tensor_v2'): tensor}
        if (module, name) not in allow:
            raise pickle.UnpicklingError('Unexpected object in tensor index')
        return allow[module, name]

    def persistent_load(self, key):
        kind, dtype, number, device, count, *view = key
        if view not in ([], [None]) or kind != 'storage' or dtype != 'f32' or not str(number).isdecimal():
            raise pickle.UnpicklingError('Unexpected storage descriptor')
        return str(number), count


def marian_index(f):
    # Pre-1.6 torch.save format has a legacy little-endian storage table.
    if Index(f).load() != 119547037146038801333356 or Index(f).load() != 1001:
        raise ValueError('Unexpected PyTorch format')
    if not Index(f).load()['little_endian']:
        raise ValueError('Wrong byte order')
    state = Index(f).load()
    offsets = {}
    for key in Index(f).load():
        count, = struct.unpack('<Q', f.read(8))
        offsets[key] = (f.tell(), count)
        f.seek(count * 4, io.SEEK_CUR)

    @contextmanager
    def storage(key):
        pos, count = offsets[key]
        f.seek(pos)
        yield f
        if f.tell() != pos + count * 4:
            raise ValueError('Wrong tensor size')

    # Only omit embeddings if both match Marian's fixed sine/cosine formula.
    phase = np.arange(512)[:, None] * np.exp(-np.log(10000.) * np.arange(256)[None, :] / 256)
    expected = np.hstack([np.sin(phase), np.cos(phase)])
    for part in ('encoder', 'decoder'):
        (key, n), _, shape = state.pop(f'model.{part}.embed_positions.weight')
        with storage(key) as inp:
            if not np.allclose(floats(inp, n).reshape(shape), expected, rtol=0, atol=1e-7):
                raise ValueError('Wrong positional embeddings')
    return state, storage


def bible_index(f):
    """Read the pinned F32 safetensors file. It has one tied embedding and no position tables."""
    size, = struct.unpack('<Q', f.read(8))
    if size != 29608:
        raise ValueError('Invalid safetensors header')
    header = json.loads(f.read(size))
    header.pop('__metadata__', None)
    state, offsets = {}, {}
    payload = f.tell()
    for name, info in header.items():
        dims = tuple(info['shape'])
        if info['dtype'] != 'F32' or len(dims) not in (1, 2):
            raise ValueError('Wrong tensor type')
        start, end = info['data_offsets']
        n = dims[0] * (dims[1] if len(dims) > 1 else 1)
        if start < 0 or end - start != n * 4 or start % 4:
            raise ValueError('Invalid safetensors extent')
        state[name] = ((name, n), 0, dims)
        offsets[name] = (payload + start, payload + end)

    @contextmanager
    def storage(key):
        start, end = offsets[key]
        f.seek(start)
        yield f
        if f.tell() != end:
            raise ValueError('Wrong tensor size')
    return state, storage


@contextmanager
def read_checkpoint(source):
    with source.open('rb') as f:
        digest = hashlib.file_digest(f, 'sha256').hexdigest()
        f.seek(0)
        if digest == BIBLE_SHA256:
            state, storage = bible_index(f)
            yield state, storage, (69667, 1024), 254, ()
        elif digest in MARIAN_VOCABS:
            state, storage = marian_index(f)
            yield state, storage, (MARIAN_VOCABS[digest], 512), 254, TIED[:2]
        elif digest == CHECKPOINT_SHA256:
            with zipfile.ZipFile(f) as z:
                root, = [n[:-8] for n in z.namelist() if n.endswith('/data.pkl')]
                state = Index(io.BytesIO(z.read(root + 'data.pkl'))).load()
                yield state, lambda k: z.open(root + 'data/' + k), (256206, 1024), 509, TIED
        else:
            raise ValueError('Wrong or damaged checkpoint. Unrecognized SHA-256: ' + digest)


def pack_checkpoint(source, output):
    with read_checkpoint(source) as (state, storage, dimensions, expected, aliases):
        for name in aliases:
            if state.pop(name) != state[EMBEDDING]:
                raise ValueError('Expected shared embeddings and classifier')
        if state[EMBEDDING][2] != dimensions or len(state) != expected:
            raise ValueError('Unexpected model architecture')
        with tempfile.NamedTemporaryFile(dir=output.parent, delete=False) as out:
            tmp = Path(out.name)
            try:
                out.write(MAGIC + struct.pack('<I', len(state)))
                for name, ((key, count), offset, shape) in state.items():
                    rows, cols = shape if len(shape) == 2 else (1, shape[0])
                    if not 1 <= len(name) < 128 or offset != 0 or count != rows * cols:
                        raise ValueError('Invalid tensor ' + name)
                    out.write(HEADER.pack(name.encode('ascii'), rows, cols))
                    with storage(key) as inp:
                        if rows == 1:
                            out.write(floats(inp, cols))
                        else:
                            write_matrix(out, inp, rows, cols)
                out.close()
                tmp.replace(output)
            finally:
                tmp.unlink(missing_ok=True)


def floats(storage, count):
    arr = np.frombuffer(storage.read(count * 4), dtype='<f4')
    if arr.size != count or not np.isfinite(arr).all():
        raise ValueError('Invalid tensor data')
    return arr


def write_matrix(out, storage, rows, cols):
    # Keep at most 1024 rows in memory. Each output row has its own FP32 scale.
    pos = out.tell()
    scales = np.empty(rows, dtype='<f4')
    out.seek(scales.nbytes, io.SEEK_CUR)
    for start in range(0, rows, 1024):
        end = min(start + 1024, rows)
        block = floats(storage, (end - start) * cols).reshape(-1, cols)
        scale = np.abs(block).max(axis=1) / np.float32(127.0)
        scale[scale == 0] = 1
        scales[start:end] = scale
        out.write(np.rint(block / scale[:, None]).clip(-127, 127).astype(np.int8))
    end = out.tell()
    out.seek(pos)
    out.write(scales)
    out.seek(end)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('checkpoint', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    if args.checkpoint.resolve() == args.output.resolve() or args.output.exists():
        parser.error('Specify a new file as the output')
    pack_checkpoint(args.checkpoint, args.output)
    with args.output.open('rb') as f:
        print(hashlib.file_digest(f, 'sha256').hexdigest(), args.output)
