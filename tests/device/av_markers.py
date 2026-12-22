"""Measure actual frame gaps and visible/audible markers in a controlled MP4."""
import argparse,json,subprocess as sp,sys
from pathlib import Path
import numpy as np

def markers(binary,timestamps):
    idx=np.flatnonzero(binary & ~np.r_[False,binary[:-1]])
    selected=[]
    for t in timestamps[idx]:
        if not selected or t-selected[-1]>.25:selected.append(float(t))
    return selected

def on_target(shifts):
    return len(shifts)==2 and all(abs(s)<=.1+1e-9 for s in shifts)

def analyze(path):
    opts=['-v','error','-protocol_whitelist','file','-f','mov','-i',str(path.resolve())]
    def read(cmd):return sp.check_output(cmd,timeout=360)
    metadata=json.loads(read(['ffprobe',*opts,'-show_entries','stream=codec_type,start_time,duration','-of','json']))
    start={}
    for track in metadata['streams']:
        start.setdefault(track['codec_type'],float(track['start_time']))
        if float(track['duration'])>2100:raise ValueError("Use a recording up to 35 minutes")
    audio0=start['audio']
    ts=read(['ffprobe',*opts,'-select_streams','v:0','-show_entries','frame=best_effort_timestamp_time','-of','csv=p=0'])
    times=np.array([float(row.split(b',')[0]) for row in ts.splitlines() if row and row[:1] in b'-0123456789'])
    pixels=read(['ffmpeg','-nostdin',*opts,'-map','0:v:0','-vf','scale=1:1:flags=area,format=gray','-vsync','0','-f','rawvideo','-'])
    levels=np.frombuffer(pixels,dtype=np.uint8)
    if len(times)<4 or len(levels)!=len(times) or np.any(np.diff(times)<=0):raise ValueError('Frame timestamps inconsistent')
    samples=np.frombuffer(read(['ffmpeg','-nostdin',*opts,'-map','0:a:0','-ac','1','-ar','8000','-f','s16le','-']),dtype='<i2')
    sound=np.abs(samples[:len(samples)//40*40].reshape(-1,40).astype(np.int32)).max(axis=1)
    flashes=markers(levels>190,times)
    tones=markers(sound>1400,audio0+np.arange(len(sound))*.005)
    dt=np.diff(times)
    if len(flashes)!=2 or len(tones)!=2:raise ValueError('Expected exactly two flashes on a dark background and two tones with silence')
    shifts=np.array(tones)-np.array(flashes)
    return dict(within_100ms=on_target(shifts),frames=len(times),mean_fps=round(float(1/np.mean(dt)),3),max_frame_gap_ms=round(float(dt.max()*1000),3),
                frame_gaps_over_1_5_median=int(np.count_nonzero(dt>1.5*np.median(dt))),
                marker_shift_ms=(shifts*1000).round(2).tolist(),drift_ms=round(float((shifts[1]-shifts[0])*1000),2),
                within_one_median_frame=bool(np.max(np.abs(shifts))<=np.median(dt)))
if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("mp4",type=Path)
    p.add_argument("--target-100ms",action="store_true",help="Check both markers against 0.33 acceptance instead of one frame")
    args=p.parse_args()
    result=analyze(args.mp4)
    print(json.dumps(result,indent=2))
    sys.exit(0 if result['within_100ms' if args.target_100ms else 'within_one_median_frame'] else 1)
