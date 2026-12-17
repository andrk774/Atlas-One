"""Build deterministic test vectors using independent type trees and decode with UnityPy 1.23.0."""
from pathlib import Path
import UnityPy,sys,struct,zipfile,hashlib,etcpak,lz4.block
from UnityPy.helpers.Tpk import get_typetree_node
from UnityPy.helpers.TypeTreeHelper import write_typetree
from UnityPy.streams import EndianBinaryWriter
from UnityPy.helpers.CompressionHelper import compress_lzma
from UnityPy.export.Texture2DConverter import compress_astc
from UnityPy.enums import TextureFormat
P=Path(sys.argv[1]);P.mkdir(exist_ok=True,parents=True)
def be(fmt,*v):return struct.pack('>'+fmt,*v)
def le(fmt,*v):return struct.pack('<'+fmt,*v)
def pad(x,a):return x+b'\0'*(-len(x)%a)
W=H=64
def pattern(k):
 return bytes(z for y in range(H) for x in range(W) for z in ((4*x+17*k)%256,(y*4+60*k)%256,200 if x//8%2==y//8%2 else 50,255))
pixels=[pattern(i) for i in range(7)]
images=[('Grid',4,pixels[0]),('Spectrum',3,bytes(c for i,c in enumerate(pixels[1]) if i%4!=3)),('Ocean',47,etcpak.compress_etc2_rgba(pixels[2],W,H)),('Dawn',50,compress_astc(pixels[3],W,H,TextureFormat(50))),('Quartz',12,etcpak.compress_bc3(pixels[4],W,H)),('Glass',45,etcpak.compress_etc2_rgb(pixels[5],W,H)),('Grass',34,etcpak.compress_etc1_rgb(pixels[6],W,H))]
name='CAB-'+'c'*32
def asset(v,fmt,tree,stream):
 version=('.'.join(map(str,v))+'f1\0').encode()
 nt=get_typetree_node(28,v+(0,))
 types=le('iBh',28,0,-1)+bytes(16)
 if tree:
  for n in nt.traverse():n.m_TypeFlags=int(n.m_Type=="Array");n.m_RefTypeHash=0
  writer=EndianBinaryWriter(endian='<');nt.dump_blob(writer,fmt);types+=writer.bytes+(bytes(4) if fmt>=21 else b'')
 pre=version+le('iBi',13,tree,1)+types+le('i',len(images))
 res=b'padding!';data=b''
 for i,(label,encoding,raw) in enumerate(images):
  external=stream and i%2==0
  fields={n.m_Name:0 for n in nt.m_Children}
  fields.update(m_Name=label,m_Width=W,m_Height=H,m_CompleteImageSize=len(raw),m_TextureFormat=encoding,
    m_MipCount=1,m_ImageCount=1,m_TextureDimension=2,m_MipmapLimitGroupName='',m_PlatformBlob=[],
    m_TextureSettings=dict(m_FilterMode=1,m_Aniso=1,m_MipBias=0.,m_WrapU=0,m_WrapV=0,m_WrapW=0),
    m_StreamData=dict(offset=len(res) if external else 0,size=len(raw) if external else 0,path=('archive:/'+name+'/'+name+'.resS') if external else ''))
  fields['image data']=b'' if external else raw
  if external:res+=raw
  writer=EndianBinaryWriter(endian='<');write_typetree(fields,nt,writer)
  d=writer.bytes
  pre=pad(pre,4)+le('q'+('Q' if fmt>=22 else 'I')+'Ii',i+1,len(data),len(d),0)
  data=pad(data+d,8)
 pre+=bytes(13 if fmt>=20 else 9)
 offset=(len(pre)+(48 if fmt>=22 else 20)+15)//16*16
 header=be("IIII",len(pre),offset+len(data),fmt,offset)+bytes(4) if fmt<22 else be("IIIII",0,0,fmt,0,0)+be("IQQQ",len(pre),offset+len(data),offset,0)
 return pad(header+pre,16)+data,res,version
def bundle(content,kind,atend):
 main,res,version=content
 whole=main+res
 def comp(x):return x if kind==0 else compress_lzma(x) if kind==1 else lz4.block.compress(x,store_size=False)
 blocks=[whole[k:k+8192] for k in range(0,len(whole),8192)]
 compressed=list(map(comp,blocks))
 info=bytes(16)+be('I',len(blocks))+b''.join(be('IIH',len(b),len(c),kind) for b,c in zip(blocks,compressed))
 info+=be('IQQI',2,0,len(main),4)+name.encode()+b'\0'+be('QQI',len(main),len(res),0)+(name+'.resS').encode()+b'\0'
 table=comp(info);data=b''.join(compressed)
 def header(n):return pad(b'UnityFS\0'+be('I',7)+b'5.x.x\0'+version+be("QIII",n,len(table),len(info),64+kind+128*atend),16)
 return header(len(header(0))+len(data)+len(table))+(data+table if atend else table+data)
dirs=[]
for idx,version,fmt,tree,method in [(0,(2022,3,25),22,True,3),(1,(2021,3,12),22,False,2),(2,(6000,0,20),22,True,1),(3,(2018,4,1),17,False,0)]:
 data=asset(version,fmt,tree,True)
 path=P/'UnityCache'/('atlas_sample_'+str(idx))/('%032x'%(idx+1))/'__data'
 path.parent.mkdir(exist_ok=True,parents=True)
 path.write_bytes(bundle(data,method,idx%2==1));dirs.append(path)
 if idx==0:
  (P/'test.assets').write_bytes(data[0]);(P/(name+'.resS')).write_bytes(data[1])
 if idx==1:(P/'inline.assets').write_bytes(asset(version,fmt,tree,False)[0])
with zipfile.ZipFile(P/'Atlas-UnityCache.zip','w',zipfile.ZIP_DEFLATED) as z:
 for path in dirs:z.write(path,path.relative_to(P))
for path in dirs+[P/'inline.assets']:
 objects=list(UnityPy.load(str(path)).objects)
 assert len(objects)==len(images),path
 for obj in objects:
  tex=obj.read();rgba=tex.image.convert('RGBA').tobytes()
  dest=P/(tex.m_Name+'.rgba')
  if path==dirs[0]:dest.write_bytes(rgba)
  else:assert dest.read_bytes()==rgba
 print('UnityPy',path.relative_to(P),len(objects),'images')
