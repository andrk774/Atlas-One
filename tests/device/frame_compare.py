"""Compare two local screen recordings of the same moving scene, without opening a network URL."""
from pathlib import Path
import argparse,json,math,statistics,subprocess

def describe(ts,target):
    if not 1<=target<=240 or len(ts)<5:raise ValueError("Нужна частота 1–240 и минимум 5 кадров")
    gaps=[b-a for a,b in zip(ts,ts[1:])]
    if not all(math.isfinite(x) and x>0 for x in gaps):raise ValueError("Нарушен порядок временных меток")
    return dict(frames=len(ts),target_fps=target,actual_fps=round(len(gaps)/sum(gaps),3),
        median_ms=round(statistics.median(gaps)*1000,3),max_gap_ms=round(max(gaps)*1000,3),
        long_gaps=sum(x*target>1.5 for x in gaps),estimated_missing=sum(max(0,round(x*target)-1) for x in gaps))

def probe(path,target):
    values=subprocess.check_output(['ffprobe','-v','error','-protocol_whitelist','file','-f','mov','-i',str(path.resolve()),
      '-select_streams','v:0','-show_entries','frame=best_effort_timestamp_time','-of','csv=p=0'],text=True,timeout=300)
    return describe([float(line.split(',')[0]) for line in values.splitlines() if line and line[0] in '0123456789-'],target)

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('before',type=Path);p.add_argument('after',type=Path)
    p.add_argument('--targets',nargs=2,required=True,type=float)
    a=p.parse_args()
    print(json.dumps({'before':probe(a.before,a.targets[0]),'after':probe(a.after,a.targets[1]),
        'scope':'Оценка по интервалам кадров при постоянном движении. Статичные сцены не подходят.'},indent=2,ensure_ascii=False))
