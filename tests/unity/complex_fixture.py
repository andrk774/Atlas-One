"""Standard table layouts with invented TypeIndices, paired to our own Complex.dll."""
import struct,zipfile
from pathlib import Path

def sample(version):
    s=bytearray(b'\0')
    def add(label):
        here=len(s)
        s.extend(label.encode()+b'\0')
        return here
    tables=[b'']*31
    tables[20]=struct.pack('<10i',add('Complex.dll'),0,0,1,-1,0,-1,1,-1,0)
    tables[19]=struct.pack('<16i8H2I',add("Complex`1"),add("Atlas.Demo"),0,-1,-1,0,0,1,0,0,-1,-1,-1,-1,-1,-1,3,0,2,0,0,0,0,0,0,0x02000002)
    for j,name in enumerate(('Grid','Groups')):
        tables[11]+=struct.pack('<iii',add(name),50+j,0x04000001+j)
    k=0
    for j,(name,key,args) in enumerate([('Total',52,[('value',53),('points',54),('item',55)]),('Echo',56,[('item',56)]),('Later',57,[('input',52)])]):
        tables[5]+=struct.pack('<3i',add(name),0,key)+(bytes(4) if version==31 else b'')+struct.pack('<3i4H',k,0 if j==1 else -1,0x06000003+j,6,0,65535,len(args))
        for arg,t in args:
            k+=1
            tables[10]+=struct.pack('<iii',add(arg),0x08000000+k,t)
    tables[2]=bytes(s)
    header=struct.pack('<II',0xfab11baf,version)
    body=bytearray()
    for chunk in tables:
        header+=struct.pack('<II',8+8*len(tables)+len(body),len(chunk))
        body+=chunk+bytes(-len(chunk)%4)
    return header+body
if __name__=="__main__":
    root=Path('app/src/test/resources')
    for version in (29,31):
        path=root/f"complex{version}/global-metadata.dat"
        path.parent.mkdir(exist_ok=True,parents=True)
        path.write_bytes(sample(version))
    with zipfile.ZipFile('Atlas-Types-Demo.zip','w',compression=zipfile.ZIP_DEFLATED) as z:
        z.write(root/'Complex.dll','Complex.dll')
        z.write(path,'31/global-metadata.dat')
    (root/'Types.zip').write_bytes(Path('Atlas-Types-Demo.zip').read_bytes())
