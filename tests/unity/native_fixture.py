"""Build resource-only ELF examples from our fixture using the NDK, never load them."""
import os,subprocess,struct,zipfile,tempfile
from pathlib import Path
from complex_fixture import sample
def native_metadata(version):
    # Different data set from Complex.dll. The native-only test has its own names.
    raw=sample(version).replace(b"Complex.dll",b"Example.dll").replace(b"Complex`1",b"Example`2").replace(b'Groups',b'Holder')
    offset,size=struct.unpack_from('<II',raw,8+8*2)
    at=offset+size
    names=bytearray(raw[:at]+b'T\0U\0'+raw[at:])
    for i in range(31):
        p,n=struct.unpack_from('<II',raw,8+8*i)
        struct.pack_into('<II',names,8+8*i,p+(4 if p>=at else 0),n+(4 if i==2 else 0))
    for index in range(2):
        name=size+index*2
        names.extend(struct.pack('<iiihh',index,name,-1,0,0))
    struct.pack_into('<II',names,8+8*12,len(names)-32,32)
    return names
if __name__=='__main__':
    target=Path('app/src/test/resources')
    ndk=Path(os.environ['ANDROID_NDK_HOME'])/'toolchains/llvm/prebuilt/linux-x86_64/bin'
    with tempfile.TemporaryDirectory() as folder:
        elf=Path(folder)/'libil2cpp.so'
        for abi,trip in [('arm64-v8a','aarch64-linux-android'),('x86_64','x86_64-linux-android'),('armeabi-v7a','armv7a-linux-androideabi'),('x86','i686-linux-android')]:
            subprocess.run([ndk/(trip+'26-clang'),'-fPIC','-nostdlib','-shared','-Wl,--pack-dyn-relocs=none','tests/unity/TypeData.c','-o',elf],check=True)
            with zipfile.ZipFile(target/('Types-'+abi+'.zip'),'w',zipfile.ZIP_DEFLATED) as z:
                z.writestr('global-metadata.dat',native_metadata(29 if abi.startswith('arm') else 31))
                z.write(elf,'lib/'+abi+'/libil2cpp.so')
