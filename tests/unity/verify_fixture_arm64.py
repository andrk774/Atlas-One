"""Compare VerifyArm.cs with this repository's fixed eleven arithmetic examples."""
import hashlib
import struct
import sys
import zipfile
from unicorn import Uc, UC_ARCH_ARM64, UC_MODE_ARM
from unicorn.arm64_const import UC_ARM64_REG_X0, UC_ARM64_REG_X1, UC_ARM64_REG_X2, UC_ARM64_REG_X30, UC_ARM64_REG_PC, UC_ARM64_REG_SP

with zipfile.ZipFile("Atlas-Project-Demo.zip") as fixture:
    data=fixture.read('lib/arm64-v8a/libil2cpp.so')
if hashlib.sha256(data).hexdigest()!='d37b29fb4cab8358467f9184f69880599ef08d39d47559c23d75410afa7c68ca':
    raise ValueError("This comparison is specific to the bundled self-authored ProjectData.c fixture")
examples=[
    (0x0b000020,), (0x52800540,), (0x6b01001f,0x1a81c000), (0x11002800,),
    (0x4b010000,), (0x1b000820,), (0x6b01001f,0x1a81c008,0x6b02011f,0x1a82b100),
    (0x7100001f,0x1a810420),
    (0x7100041f,0x52800028,0x5400010b,0x11000409,0x52800020,0x1b012000,0x51000529,0x7100053f,0x54ffffa8,0xd65f03c0,0x52800020),
    (0x11001400,),
    (0xd503233f,0xa9bf7bfd,0x910003fd,0x97fffffa,0x11001c00,0xa8c17bfd,0xd50323bf)
]
cpu=Uc(UC_ARCH_ARM64, UC_MODE_ARM)
cpu.mem_map(0x10000,4096)
cpu.reg_write(UC_ARM64_REG_SP,0x10e00)
addresses=[0x10000+i*64 for i in range(10)]
addresses.append(addresses[-1]+12)
for i,example in enumerate(examples):
    words=(() if i==10 else (0xd503245f,))+example+(0xd65f03c0,)
    binary=struct.pack('<'+'I'*len(words),*words)
    assert data.count(binary)==1
    cpu.mem_write(addresses[i],binary)
def signed(value):
    return ((value+0x80000000)&0xffffffff)-0x80000000
rows=set()
for line in sys.stdin:
    x,y,z,*want=map(int,line.split())
    rows.add((x,y,z))
    assert len(want)==len(examples)
    for i,expected in enumerate(want):
        first=abs(x)%17*(-1 if x<0 else 1) if i==8 else x
        for reg,value in zip((UC_ARM64_REG_X0,UC_ARM64_REG_X1,UC_ARM64_REG_X2,UC_ARM64_REG_X30),(first,y,z,0x10ff0)):
            cpu.reg_write(reg,value&0xffffffff)
        cpu.emu_start(addresses[i],0x10ff0,count=128)
        assert cpu.reg_read(UC_ARM64_REG_PC)==0x10ff0
        got=signed(cpu.reg_read(UC_ARM64_REG_X0))
        if got!=expected:raise AssertionError((i,x,y,z,got,expected))
if len(rows)!=1728:raise AssertionError(len(rows))
print("PASS ARM64 fixture, 11 named arithmetic functions, 1728 triples, 19008 results equal to generated C# (Unicorn 2.1.4, Mono 6.12)")
