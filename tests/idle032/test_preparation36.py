"""No ADB. Verify that no system failure can become a clean cold boot."""
import json, tempfile, unittest
from pathlib import Path
import preparation, assess_idle
from unittest.mock import patch

class TestPreparation(unittest.TestCase):
    line='12-24 08:41:31.257 1844 1868 I am_anr  : [0,2032,com.android.systemui,123,executing service]'
    def test_reject_crash_different_pid_app_and_repeat(self):
        for row in (self.line.replace('anr','crash'),self.line.replace('2032','3314'),
                    self.line.replace('com.android.systemui','ru.atlas.one'),self.line+'\n'+self.line):
            with self.assertRaises(RuntimeError):preparation.baseline(row,'2032')
    def test_refuse_additional_events(self):
        with self.assertRaises(RuntimeError):preparation.unchanged(self.line+'\n'+self.line,self.line)
        with self.assertRaises(RuntimeError):preparation.unchanged('',self.line)
    def test_dialog_only_allows_explicit_os_wait(self):
        xml='<hierarchy><node package="android" enabled="true" resource-id="android:id/aerr_wait" bounds="[10,20][100,60]"/></hierarchy>'
        self.assertEqual(preparation.wait_point(xml),('55','40'))
        with self.assertRaises(RuntimeError):preparation.wait_point(xml.replace('aerr_wait','aerr_close'))
    def test_strict_failure_remains(self):
        with patch('review.check',return_value={'verdict':'invalid','errors':['failed boot','app event']}):
            self.assertEqual(assess_idle.assess(Path('absent'))['app_idle'],'invalid')
    def test_requires_all_records_and_delay(self):
        event=preparation.baseline(self.line,'2032')
        meta=dict(acceleration='software',boot_anr=True,boot_verdict='failed',system_ui_pid='2032',app_only_baseline=event,boot_id='a',emulator_pid=5)
        state=dict(scope='app_only_after_failed_boot',system_events_before=[event],started_utc='2026-12-24T08:51:00Z')
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            (root/'boot-events.log').write_text(self.line)
            for name in ('initial','settling-0','settling-1','settling-2','before-install','postinstall'):
                (root/(name+'.log')).write_text(self.line)
                (root/(name+'-focus.log')).write_text('mCurrentFocus=Window{xyz u0 launcher/.Main}\nPID 2032\n')
            beats=[dict(stage=k,monotonic_s=t,updated_utc='2026-12-24T08:'+m+':00Z',emulator_pid=5,emulator_exit=None,boot_id='a') for k,t,m in [('checking_recovery',10,'47'),('installing',130,'49')]]
            def put():
                (root/'heartbeat.jsonl').write_text('\n'.join(json.dumps(b) for b in beats))
            put()
            self.assertEqual(assess_idle.audited_baseline(root,meta,state),120)
            beats[1]['monotonic_s']=125
            put()
            with self.assertRaises(ValueError):assess_idle.audited_baseline(root,meta,state)
