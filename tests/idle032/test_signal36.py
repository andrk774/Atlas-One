"""Use an isolated child and synthetic clocks. Real SIGTERM, no ADB and no device."""
import csv
import json
from pathlib import Path
import signal
import subprocess
import sys
import tempfile
import unittest

CHILD="""
import datetime, os, signal, sys, types
from pathlib import Path
import observe
clock=types.SimpleNamespace(t=0)
clock.time=clock.monotonic=lambda:clock.t
def sleep(delta):
    clock.t+=delta
    if clock.t>960:os.kill(os.getpid(),signal.SIGTERM)
clock.sleep=sleep
observe.time=clock
observe.now=lambda:datetime.datetime.fromtimestamp(clock.t,datetime.timezone.utc).isoformat()
observe.log=lambda *a:None
observe.events=lambda:set()
observe.identity=lambda:'e'*64
observe.get_pss=lambda pid:12000
observe.getpid=lambda:'567'
def fake(*args,**kwargs):
    return {'ro.kernel.qemu':'1','ro.product.model':'test','ro.product.cpu.abi':'x86',
            'ro.build.version.release':'9','dumpsys window windows | grep mCurrentFocus || true':
            'ru.atlas.one/.Dashboard','battery':'level: 100'}[args[-1]]
observe.phone=fake
os.environ.pop('ATLAS_SUPERVISOR_PID',None)
os.environ.pop('ATLAS_PREINSTALL_EVENT',None)
try:
    observe.run(Path(sys.argv[1]))
except RuntimeError as e:
    if 'SIGTERM' not in str(e):raise
else:raise AssertionError('signal not received')
"""


class SignalRegression(unittest.TestCase):
    def test_sigterm_in_wait_for_tenth_sample(self):
        with tempfile.TemporaryDirectory() as w:
            subprocess.run([sys.executable,'-B','-c',CHILD,w],cwd=Path(__file__).parent,
                           check=True,timeout=15)
            folder=Path(w)
            data=json.loads((folder/'status.json').read_text())
            with (folder/'samples.csv').open(newline='') as f:
                rows=list(csv.DictReader(f))
            self.assertEqual((len(rows),data['samples'],data['elapsed_s']),(9,9,960))
            self.assertEqual(data['status'],'interrupted')
            self.assertIn('SIGTERM',data['reason'])
            self.assertEqual(json.loads((folder/'checkpoint.json').read_text())['rows'],9)
