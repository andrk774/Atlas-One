"""Author a small, original gem mesh with a root animation, using Unity's 2022.3 metadata."""
import math,sys,struct,UnityPy
from pathlib import Path
from UnityPy.helpers.Tpk import get_typetree_node
from UnityPy.helpers.TypeTreeHelper import write_typetree
from UnityPy.streams import EndianBinaryWriter
def le(fmt,*v):return struct.pack('<'+fmt,*v)
def be(fmt,*v):return struct.pack('>'+fmt,*v)
def pad(x,a):return x+bytes(-len(x)%a)
def fields(n):
    if n.m_Type=='string':return ''
    if n.m_Type=='TypelessData':return b''
    if not n.m_Children:return 0
    if n.m_Children[0].m_Type=='Array':return []
    return {c.m_Name:fields(c) for c in n.m_Children}
def arr(n,key):
    return next(c for c in n.m_Children if c.m_Name==key).m_Children[0].m_Children[1]
def obj(k):
    n=get_typetree_node(k,(2022,3,25,0));d=fields(n)
    if k==43:
        sub=fields(arr(n,'m_SubMeshes'))
        pts=[(0,-1.18,0),(0,.89,0)]
        for y,r,angle in [(-.12,1,0),(.54,.78,.27)]:
            for i in range(10):
                a=i*math.pi/5+angle
                pts.append((r*math.cos(a),y,r*math.sin(a)))
        faces=[]
        for i in range(10):
            a=2+i;b=2+(i+1)%10
            faces.extend([0,a,b,a,a+10,b,b,a+10,b+10,1,b+10,a+10])
        sub.update(indexCount=len(faces),vertexCount=len(pts))
        d.update(m_Name='Prism',m_SubMeshes=[sub],m_IsReadable=True,m_IndexBuffer=list(le('H'*len(faces),*faces)))
        d['m_VertexData'].update(m_VertexCount=len(pts),m_Channels=[dict(stream=0,offset=0,format=0,dimension=3)],
            m_DataSize=b''.join(le('fff',*pt) for pt in pts))
    else:
        d.update(m_Name='Turn',m_Legacy=True,m_SampleRate=30)
        c=arr(n,'m_EulerCurves');track=fields(c)
        curve=next(f for f in c.m_Children if f.m_Name=='curve')
        for i in range(5):
            key=fields(arr(curve,'m_Curve'))
            key.update(time=float(i),value=dict(x=0.,y=i*90.,z=0.))
            track['curve']['m_Curve'].append(key)
        d['m_EulerCurves']=[track]
    w=EndianBinaryWriter(endian='<');write_typetree(d,n,w);return w.bytes
version=b'2022.3.25f1\0'
meta=version+le('iBi',13,False,2)+b''.join(le('iBh',i,0,-1)+bytes(16) for i in (43,74))+le('i',2)
data=b''
for i,t in enumerate((43,74)):
    blob=obj(t);meta=pad(meta,4)+le('qQIi',i+1,len(data),len(blob),i);data=pad(data+blob,8)
meta+=bytes(13)
offset=(len(meta)+48+15)//16*16
header=be("IIIII",0,0,22,0,0)+be("IQQQ",len(meta),offset+len(data),offset,0)
file=Path(sys.argv[1]);file.write_bytes(pad(header+meta,16)+data)
for o in UnityPy.load(str(file)).objects:
    print(o.type.name,o.read().m_Name,o.byte_size)
