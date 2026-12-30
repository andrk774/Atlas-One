#!/usr/bin/env python3
"""Build an isolated English ↔ Klingon ATLAS048 model from two local files.

python3 -B tools/neural48/merge_klingon497.py nmt.atlas48 adapter_model.safetensors tlh.atlas48

Base: facebook/nllb-200-distilled-600M as packed by quantize48.py.
Adapter: https://huggingface.co/MihaiPopa-1/NLLB-200-Distilled-600M-Klingon/tree/654160b43b909e40251d6437941fbd4e90726648
Both are CC BY-NC 4.0. Requires Python 3.11+ and NumPy. No network or pickle.

The adapter supplies the tied embedding. Its tlh_Latn row is moved into the
ace_Arab slot only in the output, keeping the original Android table size.
Use this file exclusively for eng_Latn (256047) ↔ tlh_Latn (256001).
"""

import argparse
import hashlib
import json
import os
from pathlib import Path
import struct
import tempfile

import numpy as np


BASE_SHA = '4e4fb06a3d58745fc63444573791aa67758c51b3fc1ab16968882868f8fcf72b'
ADAPTER_SHA = 'ac266eded7626a80ab7927ab83971bfa05815e769e0eea2140d9c85a39bf0a6b'
BASE_BYTES = 618441132
ADAPTER_BYTES = 1084072472
HEADER = struct.Struct('<128sII')
SLOT, KLINGON = 256001, 256204
WIDTH, RANK = 1024, 16
LORA_SCALE = np.float32(32 / RANK)  # adapter_config.json, no rsLoRA


def verify(stream, size, digest):
    if (os.fstat(stream.fileno()).st_size != size
            or hashlib.file_digest(stream, 'sha256').hexdigest() != digest):
        raise ValueError(f'Unexpected input size or SHA-256: {stream.name}')
    stream.seek(0)


def adapter_index(adapter):
    length, = struct.unpack('<Q', adapter.read(8))
    if length != 53776:
        raise ValueError('Wrong adapter header length')
    index = json.loads(adapter.read(length))
    index.pop('__metadata__', None)
    if len(index) != 386:
        raise ValueError('Wrong adapter tensor count')
    return index, 8 + length


def take(index, payload, name, dtype, shape):
    tensor = index.pop('base_model.model.' + name)
    lo, hi = tensor['data_offsets']
    size = shape[0] * shape[1] * (2 if dtype == 'F16' else 4)
    if (tensor['dtype'] != dtype or tuple(tensor['shape']) != shape
            or lo < 0 or hi - lo != size or payload + hi > ADAPTER_BYTES):
        raise ValueError('Invalid adapter tensor: ' + name)
    return payload + lo


def matrix(stream, offset, rows, cols, dtype):
    stream.seek(offset)
    return np.frombuffer(stream.read(rows * cols * np.dtype(dtype).itemsize),
                         dtype=dtype).reshape(rows, cols)


def quantize(block):
    if not np.isfinite(block).all():
        raise ValueError('Nonfinite weights')
    scales = np.max(np.abs(block), axis=1) / np.float32(127)
    scales[scales == 0] = 1
    data = np.rint(block / scales[:, None]).clip(-127, 127).astype('i1')
    return scales, data


def merge_matrix(base, adapter, out, index, payload, name, rows, cols):
    shared = name == 'model.shared.weight'
    if shared:
        if (rows, cols) != (256206, WIDTH):
            raise ValueError('Unexpected base embedding dimensions')
        shape = (KLINGON + 1, WIDTH)
        table = take(index, payload, name, 'F16', shape)
        take(index, payload, 'lm_head.weight', 'F16', shape)
    else:
        prefix = name.removesuffix('.weight')
        a = take(index, payload, prefix + '.lora_A.weight', 'F32', (RANK, cols))
        b = take(index, payload, prefix + '.lora_B.weight', 'F32', (rows, RANK))
        left = matrix(adapter, b, rows, RANK, '<f4')
        right = matrix(adapter, a, RANK, cols, '<f4')

    scales = np.frombuffer(base.read(4 * rows), dtype='<f4').copy()
    data_start = base.tell()
    scale_start = out.tell()
    out.seek(scale_start + scales.nbytes)
    # Work on at most 65536 floats at a time. Sum B @ A in a fixed order
    # without BLAS or fused operations so the result is repeatable.
    count = KLINGON if shared else rows
    step = 65536 // cols
    for i in range(0, count, step):
        j = min(count, i + step)
        if shared:
            block = matrix(adapter, table + 2 * i * cols, j - i, cols, '<f2').astype('<f4')
            if i <= SLOT < j:
                block[SLOT - i] = matrix(adapter, table + 2 * KLINGON * cols, 1, cols, '<f2')[0]
        else:
            original = matrix(base, data_start + i * cols, j - i, cols, 'i1')
            block = original * scales[i:j, None]
            delta = np.zeros_like(block)
            for k in range(RANK):
                delta += left[i:j, k, None] * right[k]
            block += LORA_SCALE * delta
        scales[i:j], packed = quantize(block)
        out.write(packed)
    if shared:
        # Slots 256204 and 256205 remain reserved, byte-for-byte from the base.
        base.seek(data_start + count * cols)
        out.write(base.read((rows - count) * cols))
    end = out.tell()
    out.seek(scale_start)
    out.write(scales)
    out.seek(end)


def merge(base, adapter, out):
    index, payload = adapter_index(adapter)
    header = base.read(12)
    if header != struct.pack('<8sI', b'ATLAS048', 509):
        raise ValueError('Unexpected ATLAS048 header')
    out.write(header)
    for _ in range(509):
        raw = base.read(HEADER.size)
        out.write(raw)
        key, rows, cols = HEADER.unpack(raw)
        if rows == 1:
            out.write(base.read(cols * 4))
        else:
            name = key.rstrip(b'\0').decode('ascii')
            merge_matrix(base, adapter, out, index, payload, name, rows, cols)
    if index or out.tell() != BASE_BYTES or base.tell() != BASE_BYTES:
        raise ValueError('Incomplete model or unmatched LoRA weights')


def build(base_path, adapter_path, output):
    if output.exists():
        raise FileExistsError(output)
    with base_path.open('rb') as base, adapter_path.open('rb') as adapter:
        verify(base, BASE_BYTES, BASE_SHA)
        verify(adapter, ADAPTER_BYTES, ADAPTER_SHA)
        with tempfile.NamedTemporaryFile(dir=output.parent) as tmp:
            merge(base, adapter, tmp)
            tmp.flush()
            tmp.seek(0)
            digest = hashlib.file_digest(tmp, 'sha256').hexdigest()
            # Publish atomically without replacing a pre-existing file.
            os.link(tmp.name, output)
    return digest


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('base', type=Path)
    parser.add_argument('adapter', type=Path)
    parser.add_argument('output', type=Path)
    args = parser.parse_args()
    print(build(args.base, args.adapter, args.output), args.output)
