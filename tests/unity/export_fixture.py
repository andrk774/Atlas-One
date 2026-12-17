"""Create original AudioClip objects and a test ZIP with a user-supplied test DLL."""
from pathlib import Path
import sys,math,struct,zlib,subprocess,zipfile
from UnityPy.helpers.Tpk import get_typetree_node
from UnityPy.helpers.TypeTreeHelper import write_typetree
from UnityPy.streams import EndianBinaryWriter
def pack(f,*x): return struct.pack('<'+f,*x)
def pad(b,n):return b+bytes(-len(b)%n)
def audio(name,at,size,fmt):
    writer=EndianBinaryWriter(endian='<')
    tree=get_typetree_node(83,(2022,3,25,0))
    data={n.m_Name:0 for n in tree.m_Children}
    data.update(m_Name=name,m_Channels=1,m_Frequency=44100,m_Length=1.,m_BitsPerSample=16,
                m_Resource=dict(m_Source='Sounds.resource',m_Offset=at,m_Size=size),m_CompressionFormat=fmt)
    write_typetree(data,tree,writer)
    return writer.bytes
def packets(ogg):
    i=0;buf=b''
    while i<len(ogg):
        assert ogg[i:i+4]==b'OggS'
        n=ogg[i+26];sizes=ogg[i+27:i+27+n];i+=27+n
        for s in sizes:
            buf+=ogg[i:i+s];i+=s
            if s<255:yield buf;buf=b''
def fsb(mode,payload,chunks=b''):
    sample=pack('Q',44100<<34 | 8<<1 | bool(chunks))+chunks
    return b'FSB5'+pack('6I',1,1,len(sample),0,len(payload),mode)+bytes(32)+sample+payload
pcm=b''.join(pack('h',int(14000*math.sin(2*math.pi*440*t/44100))) for t in range(44100))
ogg=subprocess.check_output(['ffmpeg','-loglevel','error','-f','s16le','-ar','44100','-ac','1','-i','pipe:0','-c:a','libvorbis','-q:a','4','-f','ogg','pipe:1'],input=pcm)
parts=list(packets(ogg))
vorbis=fsb(15,b''.join(pack('H',len(b))+b for b in parts[3:])+b'\0\0',pack('II',11<<25 | 4<<1,zlib.crc32(parts[2])))
sounds=[('Tone',fsb(2,pcm),0),('Chime',vorbis,1)]
side=b'Atlas One\0'
meta=b'2022.3.25f1\0'+pack('iBiiBh',13,0,1,83,0,-1)+bytes(16)+pack('i',len(sounds))
body=b''
for i,(name,data,fmt) in enumerate(sounds):
    obj=audio(name,len(side),len(data),fmt)
    meta=pad(meta,4)+pack('qQIi',i+1,len(body),len(obj),0)
    body=pad(body+obj,8)
    side+=data
meta+=bytes(13)
offset=(len(meta)+48+15)//16*16
header=struct.pack('>IIIIIIQQQ',0,0,22,0,0,len(meta),offset+len(body),offset,0)
with zipfile.ZipFile(sys.argv[2],'w',zipfile.ZIP_DEFLATED) as z:
    z.writestr('Sounds.assets',pad(header+meta,16)+body)
    z.writestr('Sounds.resource',side)
    z.write('app/src/main/assets/lab/Prism.assets','Prism.assets')
    z.write(sys.argv[1],'Managed/Assembly-CSharp.dll')
    z.write('tests/unity/Beacon.cs','Original/Beacon.cs')
