"""Only use the self-authored examples. Compile ProjectData.c with -fwrapv for the comparison."""
import ctypes as c
import re
import sys
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory
with TemporaryDirectory() as temp:
    lib=Path(temp)/'sample.so'
    src=Path('tests/unity/ProjectData.c')
    run(['cc','-fwrapv','-O2','-shared','-fPIC',str(src),'-o',str(lib)],check=True)
    dll=c.CDLL(str(lib))
    functions=[getattr(dll,name) for name in re.findall(r'int (Counter_\w+)\(',src.read_text())]
    assert len(functions)==11
    seen=set()
    for line in sys.stdin:
        x,y,z,*got=map(int,line.split())
        row=(x,y,z)
        seen.add(row)
        expected=[fn(*row[:n],None) for fn,n in zip(functions,[2,0,2,1,2,3,3,2])]
        n=abs(x)%17*(-1 if x<0 else 1)
        expected.extend([functions[8](n,y,None), functions[9](x,None), functions[10](x,None)])
        assert expected==got,(row,expected,got)
    assert len(seen)==1728,len(seen)
    print('PASS 11 generated C# methods, 1728 input triples, 19008 matching results against ProjectData.c (host, signed wrapping, includes Int32 bounds)')
