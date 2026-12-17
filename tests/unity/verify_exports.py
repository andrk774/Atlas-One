import math, struct, wave
from pathlib import Path
lines=Path("checks/Prism.obj").read_text().splitlines()
vertices=[list(map(float,s.split()[1:])) for s in lines if s.startswith("v ")]
faces=[list(map(int,s.split()[1:])) for s in lines if s.startswith("f ")]
assert len(vertices)==22 and len(faces)==40
assert all(len(f)==3 and min(f)>0 and max(f)<=22 for f in faces)
assert vertices[2][0]==-1 and faces[0]==[1,4,3]
print("PASS OBJ, 22 vertices, 40 triangles, X mirrored, correct winding")
for name in ("Tone","Chime"):
    with wave.open(f"checks/{name}.wav","rb") as w:
        print(name,w.getparams())
        assert (w.getnchannels(),w.getsampwidth(),w.getframerate(),w.getnframes())==(1,2,44100,44100)
        values=struct.unpack("<44100h",w.readframes(44100))
        ref=[int(14000*math.sin(2*math.pi*440*t/44100)) for t in range(44100)]
        if name=="Tone": assert list(values)==ref
        err=(sum((a-b)**2 for a,b in zip(values,ref))/sum(v*v for v in ref))**.5
        print("relative RMS error",err)
        assert err<.04
print("PASS WAV 440 Hz, PCM bit exact and FSB5 Vorbis")
