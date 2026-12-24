"""Check 721 scheduled observations. Never restore a stopped app, emulator or run."""
from checkpoint import Journal
import datetime as dt, json, os, re, signal, subprocess, sys, time, traceback
from pathlib import Path
from launch import VERSION, VERSION_CODE, EXPECTED, SERIAL, phone, now, write, log
PKG='ru.atlas.one'
STEP,GOAL=120,86400
def identity():
    path=phone('shell','pm','path',PKG).removeprefix('package:')
    if not re.fullmatch('/data/app/[a-zA-Z0-9._~=/+-]+/base.apk',path):
        raise ValueError('unexpected APK path')
    if phone('shell','sha256sum',path,timeout=180).split()[0]!=EXPECTED:
        raise ValueError('installed APK mismatch')
    return EXPECTED
def getpid():
    pid=phone('shell','pidof',PKG)
    if not pid.isdigit():raise ValueError('missing or multiple processes')
    return pid
def events():
    body=phone('logcat','-b','events','-d','-v','threadtime','-s','am_anr','am_crash','am_proc_died')
    return set(re.findall(r'^(\d\d-\d\d [\d:.]+).*?\b(am_anr|am_crash|am_proc_died)\s*:\s*\[[^,]*,\d+,([a-zA-Z0-9_.:-]+),',body,re.M))
def is_app(event):return event[2]==PKG or event[2].startswith(PKG+':')
def get_pss(pid):
    m=re.search(r'^\s*TOTAL(?: PSS:)?\s+(\d+)\b',phone('shell','dumpsys','meminfo',pid),re.M)
    if not m or not int(m[1]):raise ValueError('missing PSS')
    return int(m[1])
def on_stop(n,frame):raise RuntimeError('observer received '+signal.Signals(n).name)
def require_parent():
    parent=os.environ.get('ATLAS_SUPERVISOR_PID')
    if parent and str(os.getppid())!=parent:
        raise RuntimeError('supervisor disappeared')
def wait_until(deadline):
    while True:
        require_parent()
        remaining=deadline-time.monotonic()
        if remaining<=0:return
        time.sleep(min(15,remaining))
def sample_gap(index,elapsed,wall,prev,prev_wall):
    if (index and not (0<elapsed-prev<=180 and 0<wall-prev_wall<=180)) or abs(wall-elapsed)>60 or any(abs(t-index*STEP)>60 for t in (elapsed,wall)):
        raise ValueError('observation_gap')
def run(folder):
    status=folder/'status.json'
    if status.exists() or (folder/'samples.csv').exists():raise FileExistsError('new run required')
    s=dict(version=VERSION,version_code=VERSION_CODE,format=3,status='initializing',target_s=GOAL,interval_s=STEP,expected_samples=GOAL//STEP+1,
           serial=SERIAL,package=PKG,expected_sha256=EXPECTED,observer_pid=os.getpid(),missed=0,samples=0,
           events=[],elapsed_s=0,max_gap_s=0,max_wall_gap_s=0,app_anr=0,app_crash=0)
    def persist():
        s.update(updated_utc=now())
        write(status,s)
    def check_events():
        fresh=events()-known
        known.update(fresh)
        m=sorted(e for e in fresh if is_app(e))
        s['events'].extend(sorted(e for e in fresh if is_app(e) or e[2] in ('com.android.systemui','system_server')))
        anr=sum(e[1]=='am_anr' for e in m)
        crash=sum(e[1]=='am_crash' for e in m)
        s['app_anr']+=anr
        s['app_crash']+=crash
        if any(e[2] in ('com.android.systemui','system_server') for e in fresh):
            raise ValueError('system_event')
        return anr,crash,any(e[1]=='am_proc_died' and e[2]==PKG for e in m)
    for sig in (signal.SIGTERM,signal.SIGINT,signal.SIGHUP):signal.signal(sig,on_stop)
    persist()
    try:
        require_parent()
        s.update(sha256=identity(),model=phone('shell','getprop','ro.product.model'),
                 android=phone('shell','getprop','ro.build.version.release'),
                 abi=phone('shell','getprop','ro.product.cpu.abi'),emulator=phone('shell','getprop','ro.kernel.qemu')=='1')
        if (s['android'],s['abi'],s['emulator'])!=('9','x86',True):raise ValueError('unexpected Android target')
        base=getpid()
        known=events()
        fg=phone('shell','dumpsys window windows | grep mCurrentFocus || true')
        if PKG+'/' not in fg:raise ValueError('app is not in foreground')
        s.update(pid=base,initial_focus=fg,background_events_before=len(known),events_before_for_app=sum(1 for e in known if is_app(e) and e[1] in ('am_anr','am_crash')))
        if s['events_before_for_app']:raise ValueError('anr_or_crash_during_app_start')
        s['system_events_before']=sorted(e for e in known if e[1] in ('am_anr','am_crash') and e[2] in ('com.android.systemui','system_server'))
        initial=json.loads(os.environ.get('ATLAS_PREINSTALL_EVENT','null'))
        if initial:
            if s['system_events_before']!=[tuple(initial)] or initial[1:]!=['am_anr','com.android.systemui']:
                raise ValueError('unexpected_preinstall_history')
            s['scope']='app_only_after_failed_boot'
        elif s['system_events_before']:raise ValueError('system_event_before')
        with (folder/'samples.csv').open('xb') as f:
            s.update(started_utc=now(),status='running')
            start=time.monotonic();wall0=time.time()
            journal=Journal(folder,s,f)
            origin=dt.datetime.fromisoformat(s['started_utc'])
            s['due_utc']=(origin+dt.timedelta(seconds=GOAL)).isoformat()
            persist()
            prev=prev_wall=0.
            prior_stamp=None
            for i in range(GOAL//STEP+1):
                wait_until(start+i*STEP)
                # Compute maxima from the exact values readers will see in the CSV.
                elapsed=round(time.monotonic()-start,3)
                wall=round(time.time()-wall0,3)
                stamp=now();utc=dt.datetime.fromisoformat(stamp)
                utc_gap=(utc-prior_stamp).total_seconds() if prior_stamp else 0.
                s.update(elapsed_s=elapsed,wall_s=wall,
                         max_gap_s=max(s['max_gap_s'],round(elapsed-prev,3) if i else 0.),
                         max_wall_gap_s=max(s['max_wall_gap_s'],round(utc_gap,3)))
                pid=pss=bat=error=front=''
                anr=crash=0
                try:
                    sample_gap(i,elapsed,wall,prev,prev_wall)
                    if (i and not 0<utc_gap<=180) or abs((utc-origin).total_seconds()-wall)>1:
                        raise ValueError('observation_gap_utc')
                    anr,crash,died=check_events()
                    pid=getpid()
                    if pid!=base or died:raise ValueError('process_changed')
                    if anr or crash:raise ValueError('app_event')
                    pss=get_pss(pid)
                    power=phone('shell','dumpsys','battery')
                    bat=int(re.search(r'level:\s*(\d+)',power)[1])
                    front=int(PKG+'/' in phone('shell','dumpsys window windows | grep mCurrentFocus || true'))
                    s.setdefault('first_pss_kib',pss)
                    s.update(last_pss_kib=pss,max_pss_kib=max(s.get('max_pss_kib',0),pss),last_foreground=front)
                    if not front:s['samples_not_foreground']=s.get('samples_not_foreground',0)+1
                except Exception as e:
                    error=type(e).__name__+' '+str(e)[:180]
                    s['missed']+=1
                journal.save(s,[stamp,round(elapsed,3),pid,pss,bat,anr,crash,error,round(wall,3),front])
                s['samples']+=1
                log('sample',i,round(elapsed,3),pid,pss,error)
                if error:raise ValueError(error)
                persist()
                prev,prev_wall,prior_stamp=elapsed,wall,utc
            s['final_sha256']=identity()
            if any(check_events()) or getpid()!=base:raise ValueError('app_event_or_changed_pid_at_end')
            require_parent()
            if elapsed<GOAL or wall<GOAL-0.001 or (utc-origin).total_seconds()<GOAL-0.001 or s['samples']!=s['expected_samples'] or s['missed']:raise ValueError('incomplete coverage')
            s.update(status='complete',finished_utc=now())
            persist()
    except BaseException as e:
        s.update(status='interrupted',reason=type(e).__name__+' '+str(e)[:260])
        persist()
        raise
if __name__=='__main__':run(Path(sys.argv[1]))
