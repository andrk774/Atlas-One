"""Read-only check for a live or completed 0.27 run. Use the retry folder as argument."""
from datetime import datetime, timezone
import json, csv, sys
from pathlib import Path
from launch import EXPECTED, SERIAL
import re
from health import inspect
def dt(text):return datetime.fromisoformat(text)
def check(folder, instant=None):
    clock=instant or datetime.now(timezone.utc)
    meta=json.loads((folder/'supervisor.json').read_text())
    s=json.loads((folder/'status.json').read_text())
    with (folder/'samples.csv').open(newline='') as f:
        rows=list(csv.DictReader(f))
    errors=[]
    def require(ok,reason):
        if not ok:errors.append(reason)
    age=(clock-dt(s['updated_utc'])).total_seconds()
    finished=s['status']=='complete'
    require(not meta.get('boot_anr') and not meta.get('boot_error') and not s.get('system_events_before'),'failed boot')
    require(finished or s['status']=='running',s.get('reason','run incomplete'))
    require(bool(re.fullmatch('[0-9a-f]{64}',EXPECTED or '')) and meta.get('expected_sha256')==EXPECTED,'missing or mismatched reference')
    require(s.get('expected_sha256')==EXPECTED,'monitor reference')
    require(not any(e[2] in ('system_server','com.android.systemui') for e in s['events']),'system event during observation')
    require(meta['serial']==s['serial']==SERIAL and s['package']=='ru.atlas.one' and s['sha256']==EXPECTED and s['target_s']==86400 and s['interval_s']==120,'identity')
    require(s['android']=='9' and s['abi']=='x86' and s['emulator'],'wrong Android')
    require(s['samples']==len(rows) and 1<=len(rows)<=721 and s['missed']==0,'sample count or errors')
    if not rows:raise ValueError('no samples')
    if not finished:
        require(0<=age<=180,'stale status')
        require(meta['stage']=='monitoring' and 0<=(clock-dt(meta['updated_utc'])).total_seconds()<=90,'stale supervisor')
        require(meta['boot_id']==Path('/proc/sys/kernel/random/boot_id').read_text().strip(),'host restarted')
        for pid,keyword in [(meta['host_pid'],'launch.py'),(meta['emulator_pid'],'atlas027idle5578'),(s['observer_pid'],'observe.py')]:
            try:present=keyword.encode() in Path(f'/proc/{int(pid)}/cmdline').read_bytes()
            except OSError:present=False
            require(present,'missing '+keyword)
    elapsed=[float(r['elapsed_s']) for r in rows]
    wall=[(dt(r['utc'])-dt(rows[0]['utc'])).total_seconds() for r in rows]
    elapsed_wall=[float(r['wall_s']) for r in rows]
    require(all(abs(a-b)<=1 for a,b in zip(wall,elapsed_wall)),'inconsistent wall clock')
    for arr in [elapsed,wall,elapsed_wall]:
        require(all(0<b-a<=180 for a,b in zip(arr,arr[1:])),'observation gap')
        require(all(abs(x-i*120)<=60.1 for i,x in enumerate(arr)),'schedule drift')
    require(abs(elapsed[0])<1 and elapsed[-1]==s['elapsed_s'],'elapsed')
    require(all(r['pid']==s['pid'] and not r['error'] for r in rows),'PID changed or sample failed')
    mem=[int(r['pss_kib']) for r in rows]
    require(min(mem)>0 and (mem[0],mem[-1],max(mem))==(s['first_pss_kib'],s['last_pss_kib'],s['max_pss_kib']),'memory')
    counts=[sum(int(r[k]) for r in rows) for k in ('new_app_anr','new_app_crash')]
    require(counts==[0,0] and s['app_anr']==s['app_crash']==0 and not any(a[2].split(':')[0]=='ru.atlas.one' for a in s['events']),'app event')
    if finished:
        require(s.get('final_sha256')==EXPECTED and meta['stage']=='complete','final signature or supervisor')
        require(elapsed[-1]>=86400 and len(rows)==721,'24 h not observed')
    return dict(verdict='invalid' if errors else ('complete' if finished else 'running'),errors=errors,
                boot_failed=meta.get('boot_anr'),system_events_before=s.get('system_events_before',[]),
                sha256=s['sha256'],pid=s['pid'],samples=len(rows),elapsed_s=elapsed[-1],age_s=round(age,2),
                max_gap_s=max([0]+[round(b-a,3) for a,b in zip(elapsed,elapsed[1:])]),
                max_wall_gap_s=max([0]+[round(b-a,3) for a,b in zip(wall,wall[1:])]),
                first_pss=mem[0],last_pss=mem[-1],max_pss=max(mem),anr=counts[0],crashes=counts[1],
                not_foreground=sum(r['in_foreground']!='1' for r in rows),due_utc=s['due_utc'])
if __name__=='__main__':
    try:result=check(Path(sys.argv[1]))
    except Exception as e:result=dict(verdict='invalid',error=str(e))
    result['health']=inspect(Path(sys.argv[1]))
    if result['health']['issues']:result['verdict']='invalid'
    print(json.dumps(result,indent=2,ensure_ascii=False))
    sys.exit(1 if result['verdict']=='invalid' else 0)
