from pathlib import Path
import hashlib,sys
root=Path(sys.argv[1]);d=root/'seed'/'Album';d.mkdir(parents=True)
a=bytes(range(256))*2048
b=a[::-1]
(d/'A.mp4').write_bytes(a);(d/'B.bin').write_bytes(b)
data=a+b
pieces=b''.join(hashlib.sha1(data[n:n+16384]).digest() for n in range(0,len(data),16384))
(root/'both.torrent').write_bytes(b'd4:infod5:filesld6:lengthi524288e4:pathl5:A.mp4eed6:lengthi524288e4:pathl5:B.bineee4:name5:Album12:piece lengthi16384e6:pieces1280:'+pieces+b'ee')
