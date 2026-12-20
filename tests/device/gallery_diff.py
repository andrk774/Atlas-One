"""Compare Android PNG renders by relative name. A difference requires visual review."""
from pathlib import Path
import io, csv, sys, zipfile
import numpy as np
from PIL import Image

# Coordinates at 392 x 820 mdpi. Only live readings are excluded.
MASKS={'files':[(24,161,262,181),(63,216,330,253)],
       'package':[(18,237,373,390)],'wifi':[(35,99,355,159)],
       'capture':[(95,129,300,180)]}
def delta(a,b,masks=()):
    if a.shape!=b.shape:return 'geometry',-1
    changed=np.max(np.abs(a.astype(np.int16)-b.astype(np.int16)),axis=2)>18
    usable=np.ones_like(changed)
    for x,y,x1,y1 in masks:usable[y:y1,x:x1]=False
    count=np.count_nonzero(changed & usable)
    return ('review' if count>=30 else 'ok'), round(100*count/max(1,np.count_nonzero(usable)),4)
def compare(old,now):
    with zipfile.ZipFile(old) as z:
        for name in sorted(z.namelist()):
            file=Path(name)
            if file.suffix!='.png' or not file.stem.startswith(('day-','night-','oled-')):continue
            curr=Path(now)/file.name
            if not curr.is_file():
                yield file.name,'missing',-1,0
                continue
            with Image.open(io.BytesIO(z.read(name))) as a,Image.open(curr) as b:
                masks=MASKS.get(file.stem.split('-',1)[1],[])
                yield file.name,*delta(np.asarray(a.convert('RGB')),np.asarray(b.convert('RGB')),masks),len(masks)
if __name__=='__main__':
    writer=csv.writer(sys.stdout)
    writer.writerow(['PNG','Status','Changed_percent','Masks'])
    writer.writerows(compare(*sys.argv[1:]))
