#!/usr/bin/env python3
"""Build-time packaging of pinned models only. The app never calls this script.

Universal has twelve models. Add --mad to build or require Full (fourteen).
For --originals supply <name>.pt and bible.safetensors. Full also needs
model-q4k.gguf and adapter_model.safetensors. The GGUF is copied unchanged.
The adapter is merged with the verified NLLB base into a separate tlh.atlas48.
Without --mad, --verify accepts either complete edition and checks all models.
"""
import argparse
import hashlib
import pathlib
import shutil
import struct
import subprocess
import tempfile
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
ASSETS = ROOT / 'app/src/main/assets/neural48'
PREFIX = 'assets/neural48/'
MODELS = {
    'nmt': ('facebook/nllb-200-distilled-600M', 'f8d333a098d19b4fd9a8b18f94170487ad3f821d',
            '4e4fb06a3d58745fc63444573791aa67758c51b3fc1ab16968882868f8fcf72b'),
    'en-mul': ('Helsinki-NLP/opus-mt-en-mul', '726538fe4eb42fe49a0b6667f7e768cd632e85a0',
               'e45d6e646e8a7ca1ca66dc386ecf410075a3a9c99bf903823032d92eabed7f61'),
    'mul-en': ('Helsinki-NLP/opus-mt-mul-en', '8a9213036b505e535cd68b38897c9f7c07d91ddf',
               '21d4ec57084898f33c65679cf1af7843a246d9fe774767faac52cdb9ce52d7e7'),
    'en-gaa': ('Helsinki-NLP/opus-mt-en-gaa', 'a272cfd9e1f2ca87d8fcb0b02ee46a95821fa053',
               'de7ecd2d22566b3df64a296314f4344f1f77084ba8b99ba718e7d29d98fddaa3'),
    'gaa-en': ('Helsinki-NLP/opus-mt-gaa-en', 'd60c36e7dad1867891362f9176d9ef721ca2d963',
               '73bd70f8ca5e3e633098de7e818acd7c0767e81052b4eef0e052115c5b000e6a'),
    'en-crs': ('Helsinki-NLP/opus-mt-en-crs', '9aee295af635bf4e8683963a52f9c68fbb2d32e0',
               '3d955a8e2465aa430483452819b0f482e4efea563e5801a7b080cf8d54294c26'),
    'crs-en': ('Helsinki-NLP/opus-mt-crs-en', '5040a8b736b402b8b6c5824fee2203c4b8c80e17',
               '4c136ea0675a29967e943e8efc09e8dbbdacb4bf458e429626adf86477bace62'),
    'en-bcl': ('Helsinki-NLP/opus-mt-en-bcl', '5fc7dcaa41326f602ad7256291e3dfaa2a756718',
               '76929971f0d10c706bcd97b28112bc124ee569f9f8d4bf27bc215cbb4585f9ce'),
    'bcl-en': ('Helsinki-NLP/opus-mt-bcl-en', '54849572652e84453067efaf40bf2d27865ad350',
               'c9edc77251d8a4036274d9fba9877d6248eb34386553fba97980dff0c8ddbed7'),
    'bible': ('Helsinki-NLP/opus-mt-tc-bible-big-mul-mul', '4bfe9d1f5066c0fcd17b49c2f864432cbd322ed7',
              'be37ff4756abaa46b20a6b3f39cdd27347f20c6f438f29c300f00d529cbfd853'),
    'en-ru': ('Helsinki-NLP/opus-mt-en-ru', '38dc7d959c73074ee92f9e31a44ae8f942563679',
              'f0a559c193e69f023862f198fde3d2a601aec694395916690876e530b20a9cab'),
    'ru-en': ('Helsinki-NLP/opus-mt-ru-en', 'cb05b7a31ef3a716041e549371619e49c59de016',
              '73c85a7455720efdbd2304c76467ae812fc1306b1c6ece5b28696b49e6e22f02')
}
# The upstream GGUF is already quantized. Pin the LFS object by SHA-256.
MAD = ('google/madlad400-3b-mt', 'fa184c675da0b5c9e1c8694fccd4e12e2d422094',
       'ea6e5531a3e95213c7f0635988d119e078a655c09306e47851e15d4c0c3f9c37')
# This digest identifies the packed result. merge_klingon497 checks the
# upstream adapter and base checksums before reading any tensor descriptors.
TLH = ('MihaiPopa-1/NLLB-200-Distilled-600M-Klingon', '654160b43b909e40251d6437941fbd4e90726648',
       '663c5952f6a95a2d0a18768f62e3936f2dfad5bd7adb7388bedf78e80f4bc47e')
FULL_ONLY = {'mad': MAD, 'tlh': TLH}
FULL_FILES = {'mad': 'model-q4k.gguf', 'tlh': 'adapter_model.safetensors'}
FULL_BYTES = {'mad': 1654597280, 'tlh': 618441132}


def selected(mad):
    return {**MODELS, **FULL_ONLY} if mad else MODELS


def check(stream, expected):
    if hashlib.file_digest(stream, 'sha256').hexdigest() != expected:
        raise ValueError('Model checksum mismatch, expected ' + expected)


def inspect_apk(apk, mad=False, all_offsets=False):
    offsets = []
    with zipfile.ZipFile(apk) as archive, apk.open('rb') as raw:
        names = archive.namelist()
        models = selected(mad or any(PREFIX + k + '.atlas48' in names for k in FULL_ONLY))
        actual = [n for n in names if n.startswith(PREFIX) and n.endswith('.atlas48')]
        if sorted(actual) != sorted(PREFIX + key + '.atlas48' for key in models):
            raise ValueError('Missing, duplicate or unexpected neural model in APK')
        for key, (_, _, digest) in models.items():
            info = archive.getinfo(PREFIX + key + '.atlas48')
            if key in FULL_BYTES and info.file_size != FULL_BYTES[key]:
                raise ValueError('Unexpected model size: ' + info.filename)
            raw.seek(info.header_offset + 26)
            namesize, extra = struct.unpack('<HH', raw.read(4))
            offset = raw.tell() + namesize + extra
            if info.compress_type != zipfile.ZIP_STORED or offset % 4:
                raise ValueError('Expected uncompressed, aligned model: ' + info.filename)
            offsets.append(offset)
            with archive.open(info) as data:
                check(data, digest)
        # Derive required tokenizer names from the model list. A missing source
        # table must fail verification even if it was also omitted from the APK.
        tables = ['tokenizer48.bin', 'routes.tsv', 'mad49.tok']
        tables.extend(name + '.opus48' for name in MODELS if name != 'nmt')
        for name in tables:
            key = PREFIX + name
            if names.count(key) != 1 or archive.read(key) != (ASSETS / name).read_bytes():
                raise ValueError('Wrong tokenizer or routes: ' + key)
        for name in ('neural48.txt', 'cc-by-nc-4.0.txt', 'opus-apache-2.0.txt'):
            if archive.read('assets/licenses/'+name) != (ASSETS.parent/'licenses'/name).read_bytes():
                raise ValueError('Wrong license: ' + name)
        abis = {n.split('/')[1] for n in names if n.startswith('lib/') and n.endswith('.so')}
        if not abis:
            raise ValueError('No native libraries in APK')
        for abi in abis:
            if archive.read(f'lib/{abi}/libatlasnmt.so') != (ASSETS.parents[1]/'jniLibs'/abi/'libatlasnmt.so').read_bytes():
                raise ValueError('Wrong JNI library for ' + abi)
    # Preserve the three-offset CLI format unless the full model order is requested.
    print(*(offsets if all_offsets else offsets[:3]))


def obtain(options, name, repo, revision, packed):
    if options.extract:
        with zipfile.ZipFile(options.extract) as z:
            entry = PREFIX + packed.name
            if z.namelist().count(entry) != 1:
                raise ValueError('Missing or duplicate APK member: ' + entry)
            with z.open(entry) as data, packed.open('wb') as f:
                shutil.copyfileobj(data, f, 1048576)
        return
    if options.originals:
        local_file = FULL_FILES.get(name, 'bible.safetensors' if name == 'bible' else name+'.pt')
        original = options.originals / local_file
    else:
        remote = FULL_FILES.get(name, 'model.safetensors' if name == 'bible' else 'pytorch_model.bin')
        original = packed if name == 'mad' else packed.parent / remote
        url = f'https://huggingface.co/{repo}/resolve/{revision}/{remote}'
        subprocess.run(['curl', '--proto', '=https', '--proto-redir', '=https',
                        '-fLsS', '--retry', '3', '-o', str(original), url], check=True)
    if name == 'mad':
        if original != packed:
            shutil.copyfile(original, packed)
    elif name == 'tlh':
        from merge_klingon497 import build
        build(options.output / 'nmt.atlas48', original, packed)
    else:
        from quantize48 import pack_checkpoint
        pack_checkpoint(original, packed)


def prepare(options):
    if not options.mad and any((options.output / (k + '.atlas48')).exists() for k in FULL_ONLY):
        raise ValueError('Full model present. Use --mad or select a separate output directory.')
    for name, (repo, revision, digest) in selected(options.mad).items():
        output = options.output/(name+'.atlas48')
        if output.exists():
            with output.open('rb') as data:
                check(data, digest)
        else:
            with tempfile.TemporaryDirectory(dir=options.output) as scratch:
                packed = pathlib.Path(scratch)/output.name
                obtain(options, name, repo, revision, packed)
                with packed.open('rb') as data:
                    check(data, digest)
                packed.rename(output)
        print('OK', output.name, digest)


if __name__ == '__main__':
    cli = argparse.ArgumentParser(description=__doc__)
    action = cli.add_mutually_exclusive_group(required=True)
    action.add_argument('--verify', type=pathlib.Path, metavar='APK')
    action.add_argument('--extract', type=pathlib.Path, metavar='APK')
    action.add_argument('--originals', type=pathlib.Path, metavar='DIRECTORY')
    action.add_argument('--download-at-build', action='store_true')
    cli.add_argument('--output', type=pathlib.Path, default=ASSETS)
    cli.add_argument('--mad', action='store_true', help='Include or require both Full models (MADLAD Q4_K and Klingon)')
    cli.add_argument('--all-offsets', action='store_true', help='Print all model offsets when verifying')
    opts = cli.parse_args()
    if opts.verify:
        inspect_apk(opts.verify, opts.mad, opts.all_offsets)
    else:
        opts.output.mkdir(parents=True, exist_ok=True)
        prepare(opts)
