"""Start one supervised idle test independent of the invoking terminal. No automatic retries."""
import argparse
import json
import os
import subprocess
import sys
import time
from pathlib import Path

import launch

PINNED_SHA256='f64b482ee94ff6ba4fcef8f32a4ba3927ad6406e1e85dacc5c3fa11d5770f28e'


def start(prepared=False, wifi_only=False):
    if launch.ref_hash()!=PINNED_SHA256:
        raise ValueError("expected local universal APK 0.40")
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


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--start', action='store_true',help='Launch one fresh AVD')
    parser.add_argument('--wifi-only', action='store_true',help='Disable the simulated GSM modem')
    parser.add_argument('--app-after-boot',action='store_true',
        help='Allow separate app observation after a single recovered pre-install System UI ANR on software emulation. The boot still fails.')
    args=parser.parse_args()
    if not args.start:
        print('Dry run',launch.VERSION,launch.APK,launch.ref_hash()==PINNED_SHA256)
    else:
        print('Preparing Android. Check status.json for observation start.',start(args.app_after_boot,args.wifi_only))
