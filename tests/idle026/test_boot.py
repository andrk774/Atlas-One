"""Check that the OS-only trial never reads or installs the app under test."""
import os
from pathlib import Path
from types import SimpleNamespace
import json, tempfile, unittest
from unittest.mock import patch, Mock
import launch

class ColdBoot(unittest.TestCase):
    def test_hardware_mode_does_not_require_apk(self):
        def answer(*args,**opts):
            if args[0]=='emu':return launch.AVD
            if args[0]=='logcat':return ''
            query=' '.join(args[1:])
            if query=='getprop sys.boot_completed':return '1'
            if query=='getprop ro.build.version.release':return '9'
            if query=='getprop ro.product.cpu.abi':return 'x86'
            if query=='getprop init.svc.bootanim':return 'stopped'
            if 'pidof com.android.systemui' in query:return '571'
            if 'mCurrentFocus' in query:return 'mCurrentFocus=Window{ff55 u0 com.android.launcher3/.Launcher}'
            if query=='service check statusbar':return 'Service statusbar: found'
            if 'boot_id' in query:return '11111111-2222-3333-4444-555555555555'
            if query=='pm path ru.atlas.one || true':return ''
            raise AssertionError(args)
        with tempfile.TemporaryDirectory() as d,patch.dict(os.environ,{'ATLAS_SCRATCH':d}), \
             patch.object(launch,'APK',Path(d)/'absent.apk'),patch.object(launch,'phone',answer), \
             patch.object(launch.os,'access',return_value=True),patch.object(launch.socket,'socket'), \
             patch.object(launch.shutil,'disk_usage',return_value=SimpleNamespace(free=8<<30)), \
             patch.object(launch.time,'sleep'),patch.object(launch.signal,'signal'),patch.object(launch,'log'), \
             patch.object(launch.subprocess,'Popen',return_value=Mock(pid=321,poll=Mock(return_value=None))),patch.object(launch.subprocess,'run'):
            out=Path(d)/'result'
            self.assertEqual(launch.start(out,True),0)
            self.assertEqual(json.loads((out/'supervisor.json').read_text())['stage'],'boot_passed')
            self.assertFalse((out/'status.json').exists())
