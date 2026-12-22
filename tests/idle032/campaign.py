"""Prepare a reboot-aware, bounded idle campaign. Printing a plan never starts it."""
import argparse
import fcntl
import json
import os
from pathlib import Path
import shutil
import sys
import launch
import review

def readiness():
    issues=[]
    try:launch.ref_hash()
    except (ValueError,OSError):issues.append('APK отсутствует или SHA-256 не совпадает')
    if not os.access('/dev/kvm',os.R_OK | os.W_OK):issues.append('KVM недоступен')
    for p in ('emulator/emulator','platform-tools/adb','system-images/android-28/default/x86/system.img'):
        if not (launch.SDK/p).is_file():issues.append('Отсутствует '+p)
    for path,minimum in [(launch.SCRATCH,3<<30),(launch.ROOT,32<<20)]:
        if not path.is_dir() or shutil.disk_usage(path).free<minimum:issues.append('Недостаточно места в '+str(path))
    return issues

def decide(history,boot,sha):
    if not history:return 'start'
    last=history[-1]
    if last['sha256']!=sha:return 'different_apk'
    if last.get('verdict')=='complete':return 'complete'
    if last['boot']==boot:return 'same_boot'
    if len(history)>=2:return 'attempts_exhausted'
    return 'retry_on_new_boot'

def run(root,boot,sha,starter,checker):
    # Caller holds the same lock as launch.py, including the final audit.
    registry=root/'campaign.json'
    history=json.loads(registry.read_text()) if registry.exists() else []
    if history:
        last=history[-1]
        if last.get('verdict')!='complete':
            last['audit']=checker(root/last['path'])
            last['verdict']=last['audit']['verdict']
            launch.write(registry,history)
    mode=decide(history,boot,sha)
    if mode=='complete':return 0
    if mode not in ('start','retry_on_new_boot'):
        print(mode);return 1
    path='attempt-'+str(len(history)+1)+'-'+boot
    if (root/path).exists():raise FileExistsError(path)
    entry=dict(path=path,boot=boot,sha256=sha,started_utc=launch.now())
    history.append(entry)
    launch.write(registry,history)
    result=starter(root/path)
    entry['audit']=checker(root/path)
    entry['verdict']=entry['audit']['verdict']
    launch.write(registry,history)
    return int(result!=0 or entry['verdict']!='complete')

def quoted(value):
    s=str(value)
    if any(c in s for c in '\n\r\0'):raise ValueError('invalid systemd path')
    return '"'+s.replace('\\','\\\\').replace('"','\\"').replace('%','%%')+'"'

def unit():
    return '\n'.join(['[Unit]','Description=Atlas One 0.32.1 idle observation','After=local-fs.target',
        '[Service]','Type=exec','UMask=0077','Restart=no','TimeoutStopSec=120','KillMode=mixed',
        'Environment='+quoted('ATLAS_DIST='+str(launch.ROOT)),
        'Environment='+quoted('ATLAS_SDK='+str(launch.SDK)),
        'Environment='+quoted('ATLAS_SCRATCH='+str(launch.SCRATCH)),
        'ExecStart='+quoted(sys.executable.replace('$','$$'))+' -B '+quoted(str(Path(__file__).resolve()).replace('$','$$'))+' --start',
        '[Install]','WantedBy=default.target',''])

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    group=parser.add_mutually_exclusive_group()
    group.add_argument('--unit',action='store_true',help='Print a Linux user service template only')
    group.add_argument('--start',action='store_true',help='Run on a dedicated KVM host')
    args=parser.parse_args()
    if args.unit:print(unit());return 0
    problems=readiness()
    print(json.dumps(dict(version=launch.VERSION,code=launch.VERSION_CODE,sha256=launch.EXPECTED,
        issues=problems,dry_run=not args.start,seconds=86400,observations=721,step=120),ensure_ascii=False,indent=2))
    if not args.start:return 0
    if problems:return 2
    with (launch.ROOT/'run.lock').open('a') as lock:
        fcntl.flock(lock,fcntl.LOCK_EX|fcntl.LOCK_NB)
        root=launch.ROOT/'soak'/'campaign-0321'
        root.mkdir(parents=True,exist_ok=True)
        launch.sync_dir(root.parent)
        return run(root,review.boot_id(),launch.EXPECTED,launch.start,review.check)

if __name__=='__main__':sys.exit(main())
