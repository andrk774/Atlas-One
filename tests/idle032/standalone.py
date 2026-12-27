"""Start one supervised idle test independent of the invoking terminal. No automatic retries."""
import argparse
import fcntl
import re
import json
import os
import subprocess
import sys
import time
from pathlib import Path

import launch

PINNED_SHA256='8aa5744a52aaec36afa9710429780077d312dcc360cd3d7b3f2de843fe850e04'


def recovery_decision(audit, used=False):
    """An aborted run stays invalid. Never attach a new process to its CSV."""
    data=audit['strict_audit']
    reasons=set(data['errors'])
    if data['status_recorded']!='running' or 'host restarted' not in reasons:
        return 'leave'
    if used:
        return 'limit'
    lost={'host restarted','stale sample','stale status','stale supervisor',
          'missing launch.py','missing '+launch.AVD,'missing observe.py'}
    if 'failed boot' in reasons:
        if (audit.get('scope')!='app_only_after_failed_boot' or
                audit.get('pre_install_stabilization_s',0)<120 or audit.get('preparation_error')):
            return 'reject'
        reasons.remove('failed boot')
    if (audit['app_idle']!='invalid' or data['effective_status']!='interrupted'
            or reasons-lost or not {'stale supervisor','stale sample','stale status'}<=reasons
            or not data['checkpoint_ok'] or data['recorded_reason'] or data['supervisor_reason']
            or not 0<data['confirmed_samples']==data['samples']<data['expected_samples']
            or data['not_foreground'] or data['app_events'] or data['system_events']
            or data['anr'] or data['crashes']):
        return 'reject'
    return 'new_attempt'


def start(prepared=False, wifi_only=False):
    if launch.ref_hash()!=PINNED_SHA256:
        raise ValueError("expected local universal APK 0.43.1")
    out=launch.ROOT/'soak'
    out.mkdir(mode=0o700,exist_ok=True)
    env=dict(os.environ,ATLAS_DIST=str(launch.ROOT),ATLAS_APP_AFTER_BOOT=str(int(prepared)),
             ATLAS_WIFI_ONLY=str(int(wifi_only)))
    before=set(out.glob('run-*'))
    with (out/'stand.log').open('ab') as log:
        proc=subprocess.Popen([sys.executable,'-B','-u',str(launch.HERE/'launch.py')],
                              stdin=subprocess.DEVNULL,stdout=log,stderr=subprocess.STDOUT,
                              env=env,start_new_session=True,umask=0o077)
    for _ in range(100):
        if proc.poll() is not None:
            raise RuntimeError(f'supervisor exited {proc.returncode}, see {out}/stand.log')
        for attempt in set(out.glob('run-*'))-before:
            try:meta=json.loads((attempt/'supervisor.json').read_text())
            except FileNotFoundError:continue
            if meta['host_pid']==proc.pid and meta['stage']=='booting':
                return attempt
        time.sleep(.25)
    raise TimeoutError(f'check PID {proc.pid} and {out} before any retry')


def recover_once(name):
    """Explicit external checkpoint. A single retry is allowed after host loss only."""
    import assess_idle
    import review
    if not re.fullmatch(r'run-[0-9]{8}T[0-9]{6}Z', name):
        raise ValueError('expected a run directory name')
    base=launch.ROOT/'soak'
    prior=base/name
    if prior.is_symlink() or not prior.is_dir():
        raise ValueError('attempt missing or linked')
    if launch.ref_hash()!=PINNED_SHA256:
        raise ValueError('APK identity changed')
    registry=base/'recovery-0431.json'
    with (base/'recovery-0431.lock').open('a') as lock:
        fcntl.flock(lock,fcntl.LOCK_EX|fcntl.LOCK_NB)
        if registry.exists():
            return dict(action='limit',record=json.loads(registry.read_text()))
        meta=json.loads((prior/'supervisor.json').read_text())
        if (meta.get('expected_sha256')!=PINNED_SHA256 or meta.get('version')!=launch.VERSION
            or meta.get('version_code')!=launch.VERSION_CODE or meta.get('avd')!=launch.AVD
            or meta.get('serial')!=launch.SERIAL or not meta.get('boot_id')):
            raise ValueError('attempt identity changed')
        audit=assess_idle.assess(prior)
        action=recovery_decision(audit)
        if action!='new_attempt':
            return dict(action=action,audit=audit)
        if meta['boot_id']==review.boot_id() or meta['stage']!='monitoring':
            raise ValueError('no evidence of abrupt host loss during monitoring')
        # launch.py owns this lock for the entire attempt. Do not start over a live AVD.
        with (launch.ROOT/'run.lock').open('a') as guard:
            fcntl.flock(guard,fcntl.LOCK_EX|fcntl.LOCK_NB)
            if any(p.name>name for p in base.glob('run-*')):
                return dict(action='newer_attempt_exists')
            item=dict(previous=name,previous_boot=meta['boot_id'],previous_audit=audit,
                      checked_utc=launch.now(),host_boot=review.boot_id(),sha256=PINNED_SHA256,
                      state='reserved')
            # Reserve before spawn: never duplicate a run after a lost ACK.
            launch.write(registry,item)
        try:
            new=start(prepared=True,wifi_only=False)
        except Exception as exc:
            item.update(state='check_launch_log',error=str(exc))
            launch.write(registry,item)
            raise
        item.update(state='started',attempt=new.name,created_utc=launch.now())
        launch.write(registry,item)
        return dict(action='started',attempt=new.name,previous=name)


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    mode=parser.add_mutually_exclusive_group()
    mode.add_argument('--recover-once',metavar='RUN',help='One separate attempt after verified host replacement only')
    mode.add_argument('--start', action='store_true',help='Launch one fresh AVD')
    parser.add_argument('--wifi-only', action='store_true',help='Disable the simulated GSM modem')
    parser.add_argument('--app-after-boot',action='store_true',
        help='Allow separate app observation after a single recovered pre-install System UI ANR on software emulation. The boot still fails.')
    args=parser.parse_args()
    if args.recover_once:
        print(json.dumps(recover_once(args.recover_once),ensure_ascii=False,indent=2))
    elif not args.start:
        print('Dry run',launch.VERSION,launch.APK,launch.ref_hash()==PINNED_SHA256)
    else:
        print('Preparing Android. Check status.json for observation start.',start(args.app_after_boot,args.wifi_only))
