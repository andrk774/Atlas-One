from pathlib import Path
from hashlib import sha1
import sys
d=Path(sys.argv[1]);(d/'seed').mkdir(exist_ok=True,parents=True)
import random
b=random.Random(37).randbytes(1048576)
(d/'seed'/'sample.bin').write_bytes(b)
pieces=b''.join(sha1(b[n:n+16384]).digest() for n in range(0,len(b),16384))
(d/'test.torrent').write_bytes(b'd4:infod6:lengthi1048576e4:name10:sample.bin12:piece lengthi16384e6:pieces1280:'+pieces+b'ee')
