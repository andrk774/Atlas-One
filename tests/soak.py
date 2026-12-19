"""24-hour observation of the selected process. Does not start or reinstall an app."""
import argparse,csv,hashlib,json,os,re,subprocess,sys,time
from datetime import datetime,timezone
from pathlib import Path
parser=argparse.ArgumentParser()
parser.add_argument('--serial',required=True)
parser.add_argument('--port',type=int,default=5037)
parser.add_argument('--out',type=Path,default=Path('soak'))
parser.add_argument('--adb',default='adb')
parser.add_argument('--apk',type=Path,required=True,help='Reference APK of the tested build')
args=parser.parse_args()
folder=args.out.resolve();folder.mkdir(parents=True,exist_ok=True)
if (folder/'samples.csv').exists() or (folder/'status.json').exists():sys.exit('Use a new empty output directory')
PKG='ru.atlas.one'
with args.apk.open('rb') as source:
    EXPECTED=hashlib.file_digest(source,'sha256').hexdigest()
DURATION=86400
INTERVAL=120
def utc():return datetime.now(timezone.utc).isoformat()
def cmd(*items,timeout=35):
    return subprocess.run([args.adb,'-P',str(args.port),'-s',args.serial,*items],check=True,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=timeout).stdout.decode('utf8','replace').strip()
def identity():
    path=cmd('shell','pm','path',PKG).splitlines()[0].removeprefix('package:')
    if not re.fullmatch('/data/app/[a-zA-Z0-9._~=/+-]+/base[.]apk',path):raise ValueError('unexpected path')
    digest=cmd('shell','sha256sum',path,timeout=180).split()[0]
    if digest!=EXPECTED:raise ValueError('APK changed')
    return digest
def events():
    text=cmd('logcat','-b','events','-d','-v','threadtime','-s','am_anr','am_crash')
    return set(re.findall(r'^(\d\d-\d\d [\d:.]+).*?\b(am_anr|am_crash)\s*:\s*\[[^,]*,\d+,([a-zA-Z0-9_.:-]+),',text,re.M))
def persist():
    f=folder/'status.tmp'
    state.update(updated_utc=utc())
    f.write_text(json.dumps(state,ensure_ascii=False,indent=2))
    f.replace(folder/'status.json')
state=dict(status='initializing',expected_sha256=EXPECTED,target_s=DURATION,interval_s=INTERVAL,missed=0,samples=0,events=[],elapsed_s=0,max_gap_s=0)
persist()
def run():
    sha=identity()
    known=events()
    model=cmd('shell','getprop','ro.product.model')
    base=cmd('shell','pidof',PKG)
    if not base.isdigit():raise ValueError('No running process')
    state.update(status='running',sha256=sha,pid=base,model=model,
        emulator=cmd('shell','getprop','ro.kernel.qemu')=='1' or args.serial.startswith('emulator-'),
        android=cmd('shell','getprop','ro.build.version.release'),abi=cmd('shell','getprop','ro.product.cpu.abi'),
        background_events_before=len(known),events_before_for_app=sum(1 for t,k,n in known if n==PKG or n.startswith(PKG+':')))
    state.update(started_utc=utc(),package=PKG)
    persist()
    start=prev=time.monotonic()
    deadline=start+DURATION;next_at=start
    with (folder/'samples.csv').open('x',newline='',encoding='utf8') as stream:
        writer=csv.writer(stream);writer.writerow(['utc','elapsed_s','pid','pss_kib','battery_percent','new_app_anr','new_app_crash','error','battery_temperature_c'])
        while True:
            time.sleep(max(0,next_at-time.monotonic()))
            now=time.monotonic()
            elapsed=round(now-start,3);gap=now-prev;prev=now
            state.update(elapsed_s=elapsed,max_gap_s=max(state['max_gap_s'],round(gap,3)))
            pid=pss=bat=temp=err='';anr=crash=0
            try:
                pid=cmd('shell','pidof',PKG)
                if pid!=base:raise ValueError('process_changed')
                info=cmd('shell','dumpsys','meminfo',pid)
                m=re.search(r'^\s*TOTAL(?: PSS:)?\s+(\d+)\b',info,re.M)
                if not m:raise ValueError('missing_pss')
                pss=int(m[1])
                power=cmd('shell','dumpsys','battery')
                m=re.search(r'level:\s*(\d+)',power)
                bat=int(m[1]) if m else ''
                m=re.search(r'^\s*temperature:\s*(-?\d+)\s*$',power,re.M)
                if m:
                    temp=int(m[1])/10
                    state.update(last_battery_temperature_c=temp,
                                 max_battery_temperature_c=max(state.get('max_battery_temperature_c',temp),temp))
                if bat!='':
                    state.setdefault('first_battery_percent',bat)
                    state['last_battery_percent']=bat
                seen=events()
                for t,k,name in sorted(seen-known):
                    if name==PKG or name.startswith(PKG+':'):
                        if k=='am_anr':anr+=1
                        else:crash+=1
                    if name==PKG or name.startswith(PKG+':') or name in ('com.android.systemui','system_server'):
                        state['events'].append([t,k,name])
                known.update(seen)
                state.setdefault('first_pss_kib',pss);state.update(last_pss_kib=pss,max_pss_kib=max(state.get('max_pss_kib',0),pss))
            except Exception as e:
                err=str(e)[:64] if isinstance(e,ValueError) else type(e).__name__
                state['missed']+=1
            writer.writerow([utc(),elapsed,pid,pss,bat,anr,crash,err,temp]);stream.flush()
            state['samples']+=1
            if err or gap>INTERVAL+60 or anr+crash:
                state.update(status='interrupted',reason=err or ('app_event' if anr+crash else 'observation_gap'));persist();break
            if now>=deadline:
                state['final_sha256']=identity()
                if cmd('shell','pidof',PKG)!=base:raise ValueError('process_changed_at_end')
                late=sorted(e for e in events()-known if e[2]==PKG or e[2].startswith(PKG+':'))
                if late:
                    state['events'].extend(late)
                    raise ValueError('app_event_at_end')
                state['status']='complete';persist();break
            persist()
            next_at=min(deadline,next_at+INTERVAL)
try:run()
except BaseException as e:
    state.update(status='interrupted',reason=str(e)[:64] if isinstance(e,ValueError) else type(e).__name__);persist();raise
