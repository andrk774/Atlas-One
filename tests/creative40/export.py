"""Check the Android-generated argument arrays against host FFmpeg with synthetic frames and silent tracks."""
import json, subprocess, pathlib, sys
folder=pathlib.Path(sys.argv[1]).resolve()
data=json.loads((folder/'commands.json').read_text())
def encode(args):
    subprocess.run(['ffmpeg','-nostdin','-loglevel','error','-y',*args],check=True,timeout=120)
def streams(path):
    return json.loads(subprocess.check_output(['ffprobe','-loglevel','error','-show_streams','-of','json',str(path)]))['streams']
for key in ['mix0','mix1','mix2','mix3','silent','gif','mp4']:
    args=data[key]
    destinations=[pathlib.Path(y) for x,y in zip(args,args[1:]) if x=='-i']+[pathlib.Path(args[-1])]
    for name in destinations: assert folder in name.resolve().parents
    for i,name in enumerate(destinations[:-1]):
        if '%' in name.name or name.exists():continue
        silence=['-f','lavfi','-i','anullsrc=r=44100:cl=stereo']
        if name.suffix=='.audio':
            encode([*silence,'-t','2','-f','wav',str(name)])
        else:
            encode(['-f','lavfi','-i','testsrc2=s=320x240:r=30',*(silence if i!=1 else []),'-c:v','mpeg4','-threads','1','-t','2',str(name)])
    encode(args)
    files=streams(args[-1]);vs=next(t for t in files if t['codec_type']=='video')
    target=1.0 if key in ['gif','mp4'] else 4.5 if key=='silent' else data['duration'+key[-1]]
    span=float(vs['duration'])
    print(key,vs['codec_name'],vs['width'],vs['height'],'expected',round(target,3),'video',span,end=' ')
    if key.startswith('mix'):
        audio=float(next(t for t in files if t['codec_type']=='audio')['duration'])
        print('audio',audio,'delta',round(abs(audio-span),4))
        assert abs(audio-span)<0.08
    else: print()
    assert abs(span-target)<.08
    if key in ['gif','mp4']:assert int(vs['nb_frames'])==8
print('PASS 7 exports')
