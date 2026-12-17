"""Synthetic Unity v29/v31 tables. Does not depend on an installed game."""
from pathlib import Path
import os, tempfile, zipfile, subprocess, struct
pack=struct.pack
def build(version):
    tables=[b'']*31
    names=bytearray(b'\0')
    def add(s):
        n=len(names);names.extend(s.encode()+b'\0')
        return n
    def image(name,start,count,i):
        tables[20]+=pack('<10i',add(name),i,start,count,-1,0,-1,1,-1,0)
    image('Studio.dll',0,4,0);image('System.dll',4,3,1)
    def type_(label,index,flags=1,bits=0,parent=-1,methods=0,first=-1,fields=0,offset=-1,props=0,contracts=0):
        tables[19]+=pack('<16i8H2I',add(label),add('Atlas.Sample' if index<4 else 'System'),100+index,-1,parent,100+index,-1,flags,
            offset,first,-1,0 if props else -1,-1,0 if contracts else -1,-1,-1,
            methods,props,fields,0,0,0,contracts,0,bits,0x02000001+index)
    type_('BaseCounter',0)
    type_('IReadable',1,flags=0xa1)
    type_('Counter',2,parent=100,methods=14,first=0,fields=1,offset=0,props=1,contracts=1)
    type_('Level',3,bits=3,fields=4,offset=1)
    type_('Int32',4,bits=1);type_('Void',5);type_('String',6)
    tables[16]=pack('<i',101)
    tables[4]=pack('<5i',add('Value'),0,1,0,0x17000001)
    for i,(label,key) in enumerate([('_value',104),('value__',104),('Below',103),('Normal',103),('Max',103)]):
        tables[11]+=pack('<iii',add(label),key,0x04000001+i)
    for i,index in enumerate([0,1,2]):
        tables[7]+=pack('<3i',2+i,104,index)
    tables[8]=bytes([1,0,0x80,0xf0]) # zig-zag signed -1, 0, 120
    methods=[('get_Value',[]),('set_Value',['value']),('Add',['x','y']),('Seed',[]),('Larger',['a','b']),('Mixed',['x']),('Mixed',['x','y']), ('Affine',['x','y','z']), ('Limit',['x','low','high']), ('Pick',['x','y']),('Repeat',['arg0','arg1']),('Offset',['x']),('Shift',['x']),('.ctor',['initial'])]
    for i,(label,params) in enumerate(methods):
        tables[5]+=pack('<3i',add(label),2,105 if i==1 or label==".ctor" else 104)+(bytes(4) if version==31 else b'')
        tables[5]+=pack('<3i4H',len(tables[10])//12 if params else -1,-1,0x06000001+i,6 if i<2 or label==".ctor" else 22,0,65535,len(params))
        for param in params:
            tables[10]+=pack('<iii',add(param),0x08000001+len(tables[10])//12,104)
    tables[2]=bytes(names)
    header=pack('<II',0xfab11baf,version)
    body=bytearray()
    for chunk in tables:
        header+=pack('<II',8+8*len(tables)+len(body),len(chunk))
        body+=chunk+bytes(-len(chunk)%4)
    return header+body
if __name__=='__main__':
    r=Path('app/src/test/resources')
    ndk=Path(os.environ['ANDROID_NDK_HOME'])/'toolchains/llvm/prebuilt/linux-x86_64/bin'
    with tempfile.TemporaryDirectory() as tmp:
        elf=Path(tmp)/'libil2cpp.so'
        subprocess.run([ndk/'aarch64-linux-android26-clang','-fPIC','-O2','-fno-unroll-loops','-fwrapv','-nostdlib','-shared','-Wl,--pack-dyn-relocs=none','tests/unity/ProjectData.c','-o',elf],check=True)
        for v in (29,31):
            with zipfile.ZipFile(r/f'Project{v}.zip','w',zipfile.ZIP_DEFLATED) as z:
                z.writestr('global-metadata.dat',build(v))
                z.write(elf,'lib/arm64-v8a/libil2cpp.so')
                z.write(r/'RangeMath.cs','Backup/Assets/Scripts/RangeMath.cs')
                z.write(r/'RangeRoslyn.pdb','RangeRoslyn.pdb')
                z.write(r/'Beacon.pdb','Beacon.pdb')
                z.write(r/'Complex.dll','Complex.dll')
                z.write('tests/unity/AtlasChecks.tsv','AtlasChecks.tsv')
                z.write('tests/unity/UnityDeclarations.cpp','Build/Assembly-CSharp.cpp')
                z.writestr('Backup/Assets/Scripts/Notes.cs','// Подлинный комментарий из резервной копии.\nnamespace Demo { public class Notes { } }\n')
                z.writestr('Backup/Assets/Scripts/Notes.cs.meta','fileFormatVersion: 2\nguid: '+32*'a'+'\n')
                z.writestr('Backup/Assets/Scenes/Room.unity','%YAML 1.1\n%TAG !u! tag:unity3d.com,2011:\n--- !u!1001 &1\nPrefabInstance:\n  m_SourcePrefab: {fileID: 100100000, guid: '+32*'b'+', type: 3}\n')
                z.writestr('Backup/Assets/Scenes/Room.unity.meta','fileFormatVersion: 2\nguid: '+32*'c'+'\n')
                z.writestr('Backup/Assets/Prefabs/Light.prefab','%YAML 1.1\n%TAG !u! tag:unity3d.com,2011:\n--- !u!1 &1\nGameObject:\n  m_Name: Demo\n')
                z.writestr('Backup/Assets/Prefabs/Light.prefab.meta','fileFormatVersion: 2\nguid: '+32*'b'+'\n')
                z.writestr('Backup/ProjectSettings/ProjectVersion.txt','m_EditorVersion: 2022.3.20f1\n')
                z.writestr('Backup/ProjectSettings/EditorBuildSettings.asset','%YAML 1.1\nEditorBuildSettings:\n  m_Scenes:\n  - enabled: 1\n    path: Assets/Scenes/Room.unity\n    guid: '+32*'c'+'\n')
                z.writestr('Backup/Packages/manifest.json','{"dependencies":{}}\n')
        Path('Atlas-Project-Demo.zip').write_bytes((r/'Project31.zip').read_bytes())
