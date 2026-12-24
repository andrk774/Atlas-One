"""Boot a disposable dedicated Android 9 AVD and watch a single test run."""
import contextlib, argparse, re, datetime as dt, fcntl, hashlib, json, os, shutil, signal, socket, subprocess, sys, tempfile, time, traceback
from pathlib import Path

HERE=Path(__file__).resolve().parent
DEFAULT_ROOT=HERE.parents[1].with_name("Atlas-One-0391-Dist")
ROOT=Path(os.environ.get("ATLAS_DIST",DEFAULT_ROOT)).resolve()
APK=ROOT/'Atlas-One-universal.apk'
def expected():
    f=ROOT/'SHA256SUMS.txt'
    if not f.exists():return None
    rows=[x.split() for x in f.read_text().splitlines() if x.strip()]
    hashes=[r[0] for r in rows if len(r)==2 and r[1]==APK.name]
    return hashes[0] if len(hashes)==1 and re.fullmatch('[0-9a-f]{64}',hashes[0]) else None
EXPECTED=expected()
SERIAL='emulator-5582'
AVD='atlas0391idle5582'
SDK=Path(os.environ.get('ATLAS_SDK','/tmp/sdk'))
ADB=[str(SDK/'platform-tools/adb'),'-P','5093']
PHONE=ADB+['-s',SERIAL]
SCRATCH=Path(os.environ.get("ATLAS_SCRATCH","/dev/shm"))
VERSION="0.39.1-preview"
VERSION_CODE=45
def ref_hash():
    with APK.open('rb') as stream:
        actual=hashlib.file_digest(stream,'sha256').hexdigest()
    if actual!=EXPECTED:raise ValueError('reference APK changed')
    return actual

def now():return dt.datetime.now(dt.timezone.utc).isoformat()
def sync_dir(folder):
    fd=os.open(folder,os.O_RDONLY|os.O_DIRECTORY)
    try:os.fsync(fd)
    finally:os.close(fd)
def write(path,d):
    tmp=path.with_suffix('.'+str(os.getpid())+'.tmp')
    with tmp.open('w') as h:
        json.dump(d,h,indent=2,ensure_ascii=False)
        h.flush();os.fsync(h.fileno())
    tmp.replace(path)
    sync_dir(path.parent)
def heartbeat(out,meta,emu,worker):
    line={k:meta[k] for k in ('updated_utc','stage','boot_id','host_pid','emulator_pid','observer_pid','reason') if k in meta}
    line.update(boottime_s=round(time.clock_gettime(time.CLOCK_BOOTTIME),3),monotonic_s=round(time.monotonic(),3),
                emulator_exit=emu.poll() if emu else None,observer_exit=worker.poll() if worker else None,
                results_free=shutil.disk_usage(out).free,scratch_free=shutil.disk_usage(SCRATCH).free)
    try:
        line['cgroup_memory_bytes']=int(Path('/sys/fs/cgroup/memory.current').read_text())
    except (OSError,ValueError):pass
    try:
        counters=dict(x.split() for x in Path('/sys/fs/cgroup/memory.events').read_text().splitlines())
        line['cgroup_oom_kill']=int(counters['oom_kill'])
    except (OSError,KeyError,ValueError):pass
    try:
        state=json.loads((out/'status.json').read_text())
        line.update(samples=state.get('samples'),sample_updated=state.get('updated_utc'))
    except (OSError,ValueError):pass
    with (out/'heartbeat.jsonl').open('a') as f:
        print(json.dumps(line,separators=(',',':')),file=f,flush=True)
        os.fsync(f.fileno())
    return line
def guard(line,previous):
    if line['emulator_exit'] is not None:raise RuntimeError('emulator exited '+str(line['emulator_exit']))
    if line['results_free']<2*1024**2:raise RuntimeError('low results disk space')
    if line['scratch_free']<32*1024**2:raise RuntimeError('low emulator disk space')
    if previous:
        wall=(dt.datetime.fromisoformat(line['updated_utc'])-dt.datetime.fromisoformat(previous['updated_utc'])).total_seconds()
        delta=line['monotonic_s']-previous['monotonic_s']
        if not (0<wall<=180 and 0<delta<=180 and abs(wall-delta)<=60):
            raise RuntimeError('supervisor gap: UTC %.3fs, monotonic %.3fs'%(wall,delta))
def signal_exit(n,f):raise RuntimeError('signal '+signal.Signals(n).name)
def log(*values):
    print(now(),*values,flush=True)
def phone(*args,timeout=50):
    result=subprocess.run(PHONE+list(args),stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=timeout,text=True)
    if result.returncode:raise RuntimeError('adb '+args[0]+' '+(result.stderr+result.stdout).strip()[-250:])
    return result.stdout.strip()
def stop(proc):
    if proc is None or proc.poll() is not None:return
    proc.terminate()
    try:proc.wait(timeout=15)
    except subprocess.TimeoutExpired:proc.kill();proc.wait(timeout=15)
def ready(focus,events,expected_pid,actual_pid):
    if not re.fullmatch(r'[1-9][0-9]*',expected_pid) or actual_pid!=expected_pid:
        raise RuntimeError('System UI PID missing or changed')
    if not re.search(r'mCurrentFocus=Window\{[^}]+\}',focus) or re.search(
            r'Application Not Responding|isn.t responding|Application Error|has stopped|keeps stopping',
            focus,re.I):
        raise RuntimeError('no usable foreground focus')
    if re.search(r'\bam_(?:anr|crash)\s*:',events):
        raise RuntimeError('ANR or crash event during boot or install')

def check_screen(out,label,expected_pid,prior='',baseline=None):
    events=phone('logcat','-b','events','-d','-s','am_anr','am_crash')
    focus=phone('shell','dumpsys window windows | grep mCurrentFocus || true')
    current=phone('shell','pidof com.android.systemui || true')
    (out/(label+'.log')).write_text(events)
    (out/(label+'-focus.log')).write_text(focus+'\nPID '+current+'\n')
    if baseline:
        import preparation
        preparation.unchanged(events,baseline)
        ready(focus,'',expected_pid,current)
    else:
        ready(focus,prior+'\n'+events,expected_pid,current)
    if not re.search(r'statusbar:\s*found',phone('shell','service','check','statusbar')):
        raise RuntimeError('status bar unavailable')
    return events

def start(out,boot_only=False,software_trial=False):
    out.mkdir(parents=True,exist_ok=False)
    sync_dir(out.parent)
    # The supervisor's output belongs to this attempt, not the caller's pipe.
    with (out/'launch.log').open('x',buffering=1) as stream, contextlib.redirect_stdout(stream), contextlib.redirect_stderr(stream):
        return monitor(out,boot_only,software_trial)
def monitor(out,boot_only,software_trial):
    status=out/'status.json'
    meta={'boot_id':Path('/proc/sys/kernel/random/boot_id').read_text().strip(),'host_pid':os.getpid(),'serial':SERIAL,'avd':AVD,'started_utc':now(),'expected_sha256':EXPECTED,'format':3,'version':VERSION,'version_code':VERSION_CODE}
    def stage(name,**details):
        meta.update(stage=name,updated_utc=now(),**details)
        write(out/'supervisor.json',meta)
        if name not in ('monitoring','booting') or details:log(name,details)
        return heartbeat(out,meta,emu,worker)
    for sig in (signal.SIGINT,signal.SIGHUP,signal.SIGTERM):signal.signal(sig,signal_exit)
    emu=worker=None
    started_adb=False
    state='failed'
    reason=''
    with tempfile.TemporaryDirectory(prefix='atlas-0391-',dir=os.environ.get('ATLAS_SCRATCH','/dev/shm')) as w, (out/'emulator.log').open('x') as el:
        try:
            stage('preflight')
            if boot_only:
                if not software_trial and not os.access('/dev/kvm',os.R_OK|os.W_OK):
                    raise RuntimeError('KVM required for hardware cold-boot trials')
            else:
                if not EXPECTED or not re.fullmatch('[a-f0-9]{64}',EXPECTED) or not APK.exists():raise RuntimeError('missing verified APK')
                with APK.open('rb') as f:
                    if hashlib.file_digest(f,'sha256').hexdigest()!=EXPECTED:raise ValueError('APK mismatch')

            if shutil.disk_usage(out).free<5*1024**2 or shutil.disk_usage(w).free<3*1024**3:raise RuntimeError('low disk space')
            for port in (5093,5582,5583):
                with socket.socket() as sock:
                    sock.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1)
                    sock.bind(('127.0.0.1',port))
            os.environ.update(HOME=w,TMPDIR=w,ANDROID_USER_HOME=w,ANDROID_AVD_HOME=w,ANDROID_HOME=str(SDK),ANDROID_SDK_ROOT=str(SDK),ANDROID_EMULATOR_HOME=w,ANDROID_ADB_SERVER_PORT='5093',ADB_SERVER_SOCKET='tcp:127.0.0.1:5093',ANDROID_I_WANT_MY_TCG='yes')
            d=Path(w)/(AVD+'.avd');d.mkdir()
            (Path(w)/(AVD+'.ini')).write_text('avd.ini.encoding=UTF-8\npath='+str(d)+'\ntarget=android-28\n')
            cores=int(os.environ.get('ATLAS_CORES','2'))
            if cores not in (1,2):raise ValueError('unsupported AVD core count')
            meta['cores']=cores
            light=os.environ.get('ATLAS_LOW_GPU')=='1'
            if light:meta['graphics_profile']='software-320x480'
            (d/'config.ini').write_text(f"""AvdId = {AVD}
abi.type=x86
hw.cpu.arch=x86
hw.cpu.ncore={cores}
hw.ramSize=2048
hw.camera.front=none
hw.camera.back=none
hw.gpu.enabled={'no' if light else 'yes'}
hw.gpu.mode={'off' if light else 'swiftshader_indirect'}
hw.gsmModem={'no' if os.environ.get('ATLAS_WIFI_ONLY')=='1' else 'yes'}
hw.lcd.width={320 if light else 360}
hw.lcd.height={480 if light else 640}
hw.lcd.density=160
hw.lcd.vsync=10
hw.gyroscope=no
hw.sensors.magnetic_field=no
hw.sensors.humidity=no
hw.sensors.pressure=no
hw.sensors.light=no
hw.keyboard=yes
disk.dataPartition.size=6442450944
image.sysdir.1=system-images/android-28/default/x86/
tag.id=default
target=android-28
""")
            # Copy the sparse initial Android 9 disk only, never another AVD's writable overlay.
            if (not boot_only or software_trial) and os.environ.get('ATLAS_SEED'):
                shutil.copyfile(os.environ['ATLAS_SEED'],d/'userdata-qemu.img')
            subprocess.run(ADB+['start-server'],check=True,timeout=30)
            started_adb=True
            # Avoid forcing unsupported multi-threaded TCG on this x86 guest.
            accelerated=not software_trial and os.access('/dev/kvm',os.R_OK|os.W_OK)
            accel=['-accel','on'] if accelerated else ['-accel','off']
            emu=subprocess.Popen([str(SDK/'emulator/emulator'),'-avd',AVD,'-port','5582',*accel,'-gpu','off' if light else 'swiftshader_indirect','-no-window','-no-audio','-no-boot-anim','-no-snapshot','-no-metrics','-cores',str(cores)],stdout=el,stderr=subprocess.STDOUT)
            stage('booting',emulator_pid=emu.pid,acceleration='kvm' if accelerated else 'software')
            until=time.monotonic()+840
            while time.monotonic()<until:
                stage('booting')
                if emu.poll()!=None:raise RuntimeError('emulator exited '+str(emu.returncode))
                try:
                    if phone('shell','getprop','sys.boot_completed',timeout=8)=='1':break
                except (subprocess.TimeoutExpired,RuntimeError):pass
                time.sleep(5)
            else:raise TimeoutError('boot timeout')
            if phone('emu','avd','name').splitlines()[0]!=AVD:raise ValueError('unexpected AVD')
            if phone('shell','getprop','ro.build.version.release')!='9' or phone('shell','getprop','ro.product.cpu.abi')!='x86':raise ValueError('different OS')
            stage("checking_system")
            last=None
            for _ in range(24):
                time.sleep(5)
                current=phone("shell","pidof com.android.systemui || true")
                if current and last==current and phone("shell","getprop","init.svc.bootanim")!="running":break
                last=current
            else:raise RuntimeError("System UI not ready")
            stage('settling',system_ui_pid=current)
            prepared=None
            allow_preparation=(not accelerated and not boot_only and os.environ.get('ATLAS_APP_AFTER_BOOT')=='1')
            first=phone('logcat','-b','events','-d','-s','am_anr','am_crash')
            (out/'boot-events.log').write_text(first)
            try:
                if re.search(r'\bam_(?:anr|crash)\s*:',first):
                    if not allow_preparation:raise RuntimeError('ANR or crash event before installation')
                    import preparation
                    preparation.settle(out,phone,stage,first,current)
                    prepared=first
                check_screen(out,'initial',current,first,prepared)
                for number in range(3):
                    time.sleep(40 if prepared else 15)
                    check_screen(out,'settling-'+str(number),current,first,prepared)
                if not boot_only:
                    meta['source_sha256']=ref_hash()
                check_screen(out,'before-install',current,first,prepared)
            except RuntimeError as exc:
                failed=any(re.search(r'\bam_(?:anr|crash)\s*:',p.read_text()) for p in out.glob('*.log') if p.name!='emulator.log')
                stage('boot_rejected',boot_anr=failed,boot_error=str(exc))
                # Preserve the failed boot without clearing logcat or changing timeouts.
                for name,command in [('boot-system',['logcat','-b','system','-d']),
                        ('last-anr',['shell','dumpsys dropbox --print system_app_anr | head -240'])]:
                    try:(out/(name+'.log')).write_text(phone(*command,timeout=90))
                    except Exception as diagnostic_error:log(name,diagnostic_error)
                raise
            stage('boot_audit',boot_anr=bool(prepared),boot_verdict='failed' if prepared else 'passed')
            if boot_only:
                guest=phone('shell','cat /proc/sys/kernel/random/boot_id')
                if not re.fullmatch(r'[a-f0-9-]{36}',guest):raise RuntimeError('missing boot id')
                if phone('shell','pm path ru.atlas.one || true'):raise RuntimeError('APK already present')
                meta['guest_boot_id']=guest
                state='boot_passed'
                return 0
            stage('installing',expected_sha256=EXPECTED,system_ui_pid=current)
            log(phone('install','--no-streaming',str(APK),timeout=420))
            log(phone('shell','dumpsys package ru.atlas.one | grep -E "versionName|versionCode"'))
            installed=phone('shell','dumpsys','package','ru.atlas.one').split()
            if 'versionName='+VERSION not in installed or 'versionCode='+str(VERSION_CODE) not in installed:
                raise ValueError('wrong version')
            check_screen(out,'postinstall',current,baseline=prepared)
            stage('starting_app')
            phone('shell','input','keyevent','KEYCODE_WAKEUP')
            phone('shell','wm','dismiss-keyguard')
            log(phone('shell','am','start','-W','-n','ru.atlas.one/.Dashboard',timeout=150))
            stage('waiting_for_foreground')
            limit=time.monotonic()+1200
            while time.monotonic()<limit:
                focus=phone('shell','dumpsys window windows | grep mCurrentFocus || true')
                if not focus or 'mCurrentFocus=null' in focus:
                    time.sleep(2)
                    continue
                ready(focus,'',current,phone('shell','pidof com.android.systemui || true'))
                if re.search(r'ru\.atlas\.one/(?:ru\.atlas\.one)?\.Dashboard\b',focus) and (HERE/'observe.py').is_file():
                    log(focus)
                    break
                time.sleep(8)
            else:raise RuntimeError('no foreground or monitor')
            with (out/'observer.log').open('x') as obs:
                worker=subprocess.Popen([sys.executable,'-B','-u',str(HERE/'observe.py'),str(out)],
                                        env=dict(os.environ,ATLAS_SUPERVISOR_PID=str(os.getpid()),ATLAS_PREINSTALL_EVENT=json.dumps(meta.get("app_only_baseline"))),
                                        stdout=obs,stderr=subprocess.STDOUT)
                log('observer started',worker.pid)
                previous=None
                while worker.poll() is None:
                    tick=stage('monitoring',observer_pid=worker.pid)
                    guard(tick,previous)
                    previous=tick
                    # Hash checks before the first and after the final sample can take 180 s each.
                    limit=180 if tick.get('samples') not in (None,0,721) else 360
                    if time.time()-(status if status.exists() else out/'observer.log').stat().st_mtime>limit:raise RuntimeError('monitor heartbeat expired')
                    try:worker.wait(timeout=25)
                    except subprocess.TimeoutExpired:pass
                result=json.loads(status.read_text()) if status.exists() else {}
                if worker.returncode or result.get('status')!='complete':
                    raise RuntimeError('monitor exit '+str(worker.returncode)+' '+result.get('reason',''))
                meta['final_source_sha256']=ref_hash()
                if result.get('final_sha256')!=EXPECTED:raise ValueError('installed APK changed')
                if emu.poll() is not None:raise RuntimeError('emulator exited before final audit')
                state='complete'
        except BaseException as e:
            reason=str(e) or type(e).__name__
            traceback.print_exc()
        finally:
            for sig in (signal.SIGINT,signal.SIGHUP,signal.SIGTERM):signal.signal(sig,signal.SIG_IGN)
            stop(worker)
            try:
                if state!='complete' and not boot_only:
                    existing=json.loads(status.read_text()) if status.exists() else {}
                    if existing.get('status')!='interrupted':
                        existing.update(status='interrupted',reason=reason,updated_utc=now())
                        write(status,existing)
                stage(state,reason=reason)
            finally:
                stop(emu)
                if started_adb:subprocess.run(ADB+['kill-server'],timeout=30,stdout=el,stderr=subprocess.STDOUT)
    return int(state!='complete')
if __name__=='__main__':
    if not __debug__:sys.exit('Do not use -O')
    parser=argparse.ArgumentParser()
    mode=parser.add_mutually_exclusive_group()
    mode.add_argument('--check-software-boot',type=Path,help='Separate software-emulation trial. Never counts towards KVM trials.')
    mode.add_argument('--check-boot',type=Path,help='Only check a fresh AVD under KVM. No APK installation.')
    args=parser.parse_args()
    lock_dir=ROOT if not (args.check_boot or args.check_software_boot) else HERE
    if lock_dir==ROOT:
        if not ROOT.is_dir():sys.exit('Missing release directory: '+str(ROOT))
        (ROOT/'soak').mkdir(exist_ok=True)
    lock=(lock_dir/'run.lock').open('a')
    fcntl.flock(lock,fcntl.LOCK_EX|fcntl.LOCK_NB)
    if args.check_software_boot:sys.exit(start(args.check_software_boot,boot_only=True,software_trial=True))
    if args.check_boot:sys.exit(start(args.check_boot,boot_only=True))
    sys.exit(start(ROOT/'soak'/('run-'+dt.datetime.now(dt.timezone.utc).strftime('%Y%m%dT%H%M%SZ'))))
