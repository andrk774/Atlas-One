"""Rebuild the managed engine and JNI bridge from local, verified NuGet files."""
import hashlib, os, shutil, subprocess, sys, tempfile
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED

root=Path(__file__).resolve().parent
main=root.parent/'app/src/main'
packs=Path(sys.argv[1]).resolve()
ndk=Path(os.environ['ANDROID_NDK_HOME'])/'toolchains/llvm/prebuilt/linux-x86_64/bin'
pins={n:d for d,n in (line.split() for line in (root/'packages.sha256').read_text().splitlines())}

def extract(source,destination):
    f=packs/(source+'.zip')
    if hashlib.file_digest(f.open('rb'),'sha256').hexdigest()!=pins[f.name]:
        raise ValueError(f)
    with ZipFile(f) as z:
        z.extractall(destination)
def pack(name,files):
    path=main/'assets/ilspy'/(name+'.zip')
    path.parent.mkdir(exist_ok=True,parents=True)
    with ZipFile(path,'w',ZIP_DEFLATED) as z:
        for f in files:z.write(f,f.name)
with tempfile.TemporaryDirectory() as tmp:
    base=Path(tmp)
    for directory in ('roslyn','spy','ref','arm','android','x86','x64'):
        extract(directory,base/directory)
    work=base/'managed'
    work.mkdir()
    shutil.copy(base/'spy/lib/netstandard2.0/ICSharpCode.Decompiler.dll',work)
    (work/'refs.rsp').write_text(''.join('-r:"'+str(path)+'"\n' for path in sorted((base/'ref/ref/net8.0').glob('*.dll'))))
    subprocess.run(['dotnet',base/'roslyn/tasks/netcore/bincore/csc.dll','-nologo','-noconfig','-nostdlib',
                    '-optimize+','-deterministic','@refs.rsp','-r:ICSharpCode.Decompiler.dll','-target:library',
                    '-out:AtlasEngine.dll',root/'Engine.cs',root/'Signatures.cs'],cwd=work,check=True)
    shutil.copy(work/'AtlasEngine.dll',root)
    pack('common',[work/'ICSharpCode.Decompiler.dll',work/'AtlasEngine.dll']+
         sorted((base/'android/runtimes/android-arm64/lib/net10.0').glob('*.dll')))
    for folder,rid,abi,triple in [('x86','x86','x86','i686-linux-android'),('android','arm64','arm64-v8a','aarch64-linux-android'),
                                 ('x64','x64','x86_64','x86_64-linux-android'),('arm','arm','armeabi-v7a','armv7a-linux-androideabi')]:
        native=base/folder/'runtimes'/('android-'+rid)/'native'
        dest=main/'jniLibs'/abi
        dest.mkdir(parents=True,exist_ok=True)
        for f in list(native.glob('libSystem*.so'))+[native/'libmonosgen-2.0.so',native/'libmono-component-marshal-ilgen.so']:
            shutil.copy(f,dest)
        if abi=='x86':
            shutil.copy(native/'libSystem.Security.Cryptography.Native.Android.jar',main.parent.parent/'libs')
        pack(abi,[native/'System.Private.CoreLib.dll'])
        subprocess.run([ndk/(triple+'26-clang'),'-O2','-fPIC','-shared','-Wl,-z,max-page-size=16384','-Wl,--no-undefined',
                        root/'bridge.c','-L'+str(native),'-lmonosgen-2.0','-llog','-o',dest/'libatlasmanaged.so'],check=True)
