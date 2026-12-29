"""Run graphs produced by Edit44Test with a local, trusted test directory."""
import json
from pathlib import Path
from fractions import Fraction
import subprocess
import sys

folder = Path(sys.argv[1]).resolve()
scenarios = json.loads((folder / 'edit44.json').read_text())

def run(*args):
    subprocess.run(['ffmpeg', '-nostdin', '-loglevel', 'error', '-y', *args], check=True, timeout=160)

def media(path):
    return json.loads(subprocess.check_output(
        ['ffprobe', '-loglevel', 'error', '-show_streams', '-of', 'json', str(path)]))['streams']

for key, case in scenarios.items():
    args = case['args']
    dest = Path(args[-1])
    assert dest.parent == folder and dest.name == key
    for flag, name in zip(args,args[1:]):
        if flag != '-i':
            continue
        path = Path(name).resolve()
        assert folder in path.parents
        if path.exists():
            continue
        tone = ['-f','lavfi','-i','sine=f=440:r=44100:d=3.5']
        if path.suffix == '.audio':
            run(*tone,'-f','wav',name)
        else:
            assert path.suffix == '.mp4'
            run('-f','lavfi','-i','testsrc2=s=320x180:r=30:d=3.5',*tone,
                '-c:v','mpeg4','-threads','1','-c:a','aac',name)
    run(*args)
    tracks = {s['codec_type']:s for s in media(dest)}
    assert ('audio' in tracks) == case['audio']
    assert ('video' in tracks) == (dest.suffix == '.mp4')
    if 'video' in tracks:
        v = tracks['video']
        assert (v['width'],v['height']) == (case['width'],case['height'])
        assert Fraction(v['r_frame_rate']) == case['rate']
    durations = {k:float(v['duration']) for k,v in tracks.items()}
    print(key,case['duration']/1000, durations, flush=True)
    for duration in durations.values():
        assert abs(duration-case['duration']/1000) <= .08
    assert max(durations.values())-min(durations.values()) <= .08
    run('-i', str(dest), '-f','null','-')
print('PASS', len(scenarios), 'exports')
