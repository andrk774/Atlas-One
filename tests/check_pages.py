"""Check ELF PT_LOAD alignment in the native Android libraries of an APK."""
from pathlib import Path
import struct
import sys
import zipfile

def alignment(data):
    if data[:6] != b'\x7fELF\x02\x01':
        raise ValueError('Expected a 64-bit little-endian ELF file')
    off, = struct.unpack_from('<Q', data, 32)
    size, count = struct.unpack_from('<HH', data, 54)
    if size < 56 or off + count*size > len(data):
        raise ValueError('Invalid ELF program header table')
    loads = []
    for i in range(count):
        kind, _, pos, addr, _, _, _, align = struct.unpack_from('<II6Q',data,off+i*size)
        if kind == 1:
            if (addr-pos) % 16384 or not align or align & (align-1):
                raise ValueError('Invalid segment alignment')
            loads.append(align)
    return min(loads)

def verify(path, arm_only):
    seen=set()
    wrong=[]
    with zipfile.ZipFile(path) as z:
        for f in z.namelist():
            if not f.startswith('lib/') or not f.endswith('.so'):continue
            abi=f.split('/')[1]
            seen.add(abi)
            if abi not in ('arm64-v8a','x86_64'):continue
            align=alignment(z.read(f))
            print(f,align)
            if align<16384:wrong.append(f)
    expected={'arm64-v8a'} if arm_only else {'arm64-v8a','armeabi-v7a','x86','x86_64'}
    if seen!=expected or wrong:raise ValueError((seen,wrong))
    print('PASS 16 KiB ELF alignment',Path(path).name)

if __name__=='__main__':
    verify(sys.argv[1],'--arm64' in sys.argv)
