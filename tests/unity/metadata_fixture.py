"""Minimal synthetic tables with our own example names. No executable or native code."""
import struct,sys
from pathlib import Path
def sample(version):
    s=bytearray(b'\0')
    def add(label):
        here=len(s)
        s.extend(label.encode()+b'\0')
        return here
    tables=[b'']*31
    tables[20]=struct.pack('<10i',add('Assembly-CSharp.dll'),0,0,1,-1,0,-1,1,-1,0)
    tables[19]=struct.pack('<16i8H2I',add("Beacon"),add("Atlas.Demo"),0,-1,-1,0,-1,1,0,0,-1,-1,-1,-1,-1,-1,3,0,1,0,0,0,0,0,0,0x02000001)
    tables[20]+=struct.pack('<10i',add('mscorlib.dll'),1,1,2,-1,0,-1,1,-1,0)
    # The actual TypeIndex values deliberately differ from the row offsets.
    for label,code in [('Int32',81),('String',24)]:
        tables[19]+=struct.pack('<16i8H2I',add(label),add("System"),code,-1,-1,code,-1,1,*([-1]*8),*([0]*8),int(code==81),0x02000000+code)
    tables[11]=struct.pack('<iii',add('Offset'),81,0x04000001)
    k=0
    for index,(method,args) in enumerate([('Level',['x','y']),('Title',[]),('Sign',['value'])]):
        tables[5]+=struct.pack('<3i',add(method),0,24 if method=='Title' else 81)+(bytes(4) if version==31 else b'')+struct.pack('<3i4H',k if args else -1,-1,0x06000001+index,22,0,65535,len(args))
        for arg in args:
            k+=1
            tables[10]+=struct.pack('<iii',add(arg),0x08000000+k,81)
    tables[2]=bytes(s)
    header=struct.pack('<II',0xfab11baf,version)
    body=bytearray()
    for chunk in tables:
        header+=struct.pack('<II',8+8*len(tables)+len(body),len(chunk))
        body+=chunk+bytes(-len(chunk)%4)
    return header+body
if __name__=="__main__":
    for ver in (29,31):
        path=Path(sys.argv[1])/str(ver)/"global-metadata.dat"
        path.parent.mkdir(exist_ok=True,parents=True)
        path.write_bytes(sample(ver))
