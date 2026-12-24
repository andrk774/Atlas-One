"""Optional one-shot service on a Linux test host. Dry run unless --start is explicit."""
import argparse
import os
from pathlib import Path
import shlex
import shutil
import subprocess
import sys

from launch import HERE, ROOT, SCRATCH, SDK, EXPECTED, APK


def command():
    return [
        'systemd-run', '--user', '--collect', '--unit=atlas-one-0391-idle',
        '--property=Type=exec', '--property=Restart=no', '--property=KillMode=mixed',
        '--property=TimeoutStopSec=120s', '--property=UMask=0077',
        '--working-directory=' + str(ROOT), '--setenv=ATLAS_SDK=' + str(SDK),
        '--setenv=ATLAS_DIST=' + str(ROOT), '--setenv=ATLAS_SCRATCH=' + str(SCRATCH),
        'systemd-inhibit', '--what=sleep:idle', '--mode=block', '--why=Atlas One idle observation',
        sys.executable, '-B', '-u', str(HERE / 'launch.py'),
    ]


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--start', action='store_true', help='Start a single 24-hour run on this Linux host')
    args = parser.parse_args(argv)
    if not args.start:
        print('DRY RUN', shlex.join(command()))
        return
    if not Path('/run/systemd/system').is_dir():
        parser.error('systemd unavailable. Choose a continuously available test host.')
    if not shutil.which('systemd-inhibit'):
        parser.error('No systemd sleep inhibitor installed')
    if not os.access('/dev/kvm', os.R_OK | os.W_OK):
        parser.error('KVM unavailable. This service needs a Linux host with KVM.')
    for item in ['platform-tools/adb', 'emulator/emulator', 'system-images/android-28/default/x86/system.img']:
        if not (SDK / item).is_file():
            parser.error('Missing SDK file ' + str(SDK / item))
    import hashlib
    with APK.open('rb') as f:
        if hashlib.file_digest(f,'sha256').hexdigest()!=EXPECTED:parser.error('APK mismatch')
    subprocess.run(command(), check=True)


if __name__ == '__main__':
    main()
