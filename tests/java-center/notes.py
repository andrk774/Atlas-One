"""Generate three short local samples for Touch.jar."""
import math,struct,sys,wave
from pathlib import Path
for name,hz in [('do',261.63),('mi',329.63),('sol',392)]:
    with wave.open(str(Path(sys.argv[1])/(name+'.wav')),'wb') as w:
        w.setparams((1,2,16000,0,'NONE','not compressed'))
        w.writeframes(b''.join(struct.pack('<h',int(6300*math.sin(2*math.pi*i*hz/16000)*min(i/100,1)*(1-i/6400)**2)) for i in range(6400)))
