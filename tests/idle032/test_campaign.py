import json,tempfile,unittest
from pathlib import Path
from unittest.mock import Mock
import campaign
import test_reliability

class Campaign(unittest.TestCase):
    def test_reboot_is_distinct_and_bounded(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            start=Mock(side_effect=[RuntimeError('restart'),1])
            check=Mock(return_value={'verdict':'invalid','confirmed_samples':18})
            with self.assertRaisesRegex(RuntimeError,'restart'):
                campaign.run(root,'boot1','first',start,check)
            for newboot,sha,runs in [('boot1','first',1),('boot2','second',1),('boot2','first',2),('boot3','first',2)]:
                self.assertEqual(1,campaign.run(root,newboot,sha,start,check))
                self.assertEqual(start.call_count,runs)
            self.assertNotEqual(start.call_args_list[0],start.call_args_list[1])
            self.assertEqual(json.loads((root/'campaign.json').read_text())[0]['audit']['confirmed_samples'],18)
    def test_completed_is_not_relaunched(self):
        with tempfile.TemporaryDirectory() as tmp:
            ok=Mock(return_value={'verdict':'complete'})
            start=Mock(return_value=0)
            for boot in ['one','two']:
                self.assertEqual(campaign.run(Path(tmp),boot,'same',start,ok),0)
            start.assert_called_once()
    def test_generate_only(self):
        self.assertIn('Restart=no',campaign.unit())
        self.assertIn(' --start',campaign.unit())
    def full(self):
        fixture=test_reliability.Reliability()
        fixture.setUp()
        self.addCleanup(fixture.doCleanups)
        fixture.complete()
        return fixture
    def test_middle_value_changed(self):
        f=self.full()
        csv=f.csv.read_text().splitlines(keepends=True)
        csv[320]=csv[320].replace('20000','19999')
        f.csv.write_bytes(''.join(csv).replace('\n','\r\n').encode())
        f.reject('checkpoint mismatch')
    def test_reference_changed(self):
        f=self.full()
        f.alter(f.control,final_source_sha256='0'*64)
        f.reject('reference APK changed or not verified')
    def test_terminal_hash_without_checkpoint(self):
        f=self.full()
        (f.out/'checkpoint.json').unlink()
        f.reject('checkpoint mismatch')
    def test_distinct_events(self):
        f=self.full()
        f.alter(f.status,events=[['when','am_anr','com.android.systemui'],['when','am_crash','ru.atlas.one']])
        report=f.reject('system event')
        self.assertEqual(len(report['app_events']),1)
        self.assertEqual(len(report['system_events']),1)
    def test_boot_event_not_hidden(self):
        f=self.full()
        (f.out/'before-install.log').write_text('19:34:44.317 am_anr : [0,2034,com.android.systemui]')
        self.assertEqual(len(f.reject('failed boot')['boot_log_events']),1)
