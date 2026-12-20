"""Synthetic monitor tests only; no ADB, no emulator, no real measurements."""
from unittest.mock import patch
from datetime import datetime,timezone,timedelta
from types import SimpleNamespace
from pathlib import Path
import tempfile,unittest,json,signal
import observe,review,launch
class Tests(unittest.TestCase):
    def setUp(self):
        for module in (observe,review):
            mock=patch.object(module,'EXPECTED','c'*64)
            mock.start();self.addCleanup(mock.stop)
        tmp=tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.o=Path(tmp.name)
        self.sec=0;self.wall=0;self.pid='9000';self.ev=set()
        self.epoch=datetime(2000,1,1,tzinfo=timezone.utc)
    def sleep(self,n):
        self.sec+=n; self.wall+=n
    def simulate(self,hook=lambda:None):
        def wake(n):self.sleep(n);hook()
        def fake(*cmd,**kw):
            return {'ro.kernel.qemu':'1','ro.product.model':'test','ro.product.cpu.abi':'x86','ro.build.version.release':'9',
                    'dumpsys window windows | grep mCurrentFocus || true':'ru.atlas.one/.Dashboard','battery':'level: 100'}[cmd[-1]]
        clock=SimpleNamespace(time=lambda:self.wall,monotonic=lambda:self.sec,sleep=wake)
        with patch.multiple(observe,time=clock,identity=lambda:observe.EXPECTED,events=lambda:set(self.ev),getpid=lambda:self.pid,get_pss=lambda pid:20000,
                            phone=fake,log=lambda *args:None,now=lambda:(self.epoch+timedelta(seconds=self.wall)).isoformat()),patch('signal.signal'),patch('os.fsync'):
            observe.run(self.o)
    def test_schedule(self):
        self.simulate()
        (self.o/'supervisor.json').write_text(json.dumps(dict(version=observe.VERSION,serial=observe.SERIAL,expected_sha256=observe.EXPECTED,stage='complete')))
        # No supervisor heartbeat history in this stand-alone observer fixture.
        check=review.check(self.o)
        self.assertEqual(check['confirmed_samples'],721)
        self.assertTrue(check['checkpoint_ok'])
        self.assertIn('wrong protocol or version code',check['errors'])
        with self.assertRaises(FileExistsError):self.simulate()
    def fail_at(self,hook,cause):
        with self.assertRaisesRegex(ValueError,cause):self.simulate(hook)
        self.assertEqual(json.loads((self.o/'status.json').read_text())['status'],'interrupted')
    def test_system_hang_does_not_pass_after_recovery(self):
        self.simulate()
        (self.o/'supervisor.json').write_text(json.dumps(dict(version=observe.VERSION,serial=observe.SERIAL,expected_sha256=observe.EXPECTED,stage='complete',boot_anr=True)))
        result=review.check(self.o)
        self.assertEqual(result['verdict'],'invalid')
        self.assertIn('failed boot',result['errors'])
    def test_boot_rejects_anr_with_stable_pid_and_ready_service(self):
        with self.assertRaisesRegex(RuntimeError,'focus'):
            launch.ready("mCurrentFocus=Window{63cb109 u0 Application Not Responding: com.android.systemui}",'','2034','2034')
    def test_early_crash_without_open_dialog_still_fails(self):
        with self.assertRaisesRegex(RuntimeError,'event'):
            launch.ready('mCurrentFocus=Window{123 u0 com.android.launcher3/.Launcher}',
                         '12-18 19:34:44.317 1780 1841 I am_anr : [0,2034,com.android.systemui,0,test]','2034','2034')
    def test_boot_does_not_allow_null_focus_or_changed_process(self):
        with self.assertRaisesRegex(RuntimeError,'focus'):
            launch.ready('mCurrentFocus=null','','2100','2100')
        with self.assertRaisesRegex(RuntimeError,'PID'):
            launch.ready('mCurrentFocus=Window{abcd u0 com.android.launcher3/.Launcher}','','2100','2101')
    def test_ready_with_actual_window(self):
        launch.ready('mCurrentFocus=Window{abcd u0 com.android.launcher3/.Launcher}','','2100','2100')
    def test_boot_events_before_observer(self):
        self.ev.add(('T','am_anr','com.android.systemui'))
        self.fail_at(lambda:None,'system_event_before')
    def test_stop(self):
        with self.assertRaisesRegex(RuntimeError,'SIGTERM'):self.simulate(lambda:observe.on_stop(signal.SIGTERM,None))
        self.assertIn('SIGTERM',json.loads((self.o/'status.json').read_text())['reason'])
    def test_pid(self):self.fail_at(lambda:setattr(self,'pid','9001'),'process_changed')
    def test_utc_gap(self):self.fail_at(lambda:setattr(self,'wall',7200),'observation_gap')
    def test_missed_interval(self):self.fail_at(lambda:self.sleep(80),'observation_gap')
    def test_anr(self):self.fail_at(lambda:self.ev.add(('T','am_anr','ru.atlas.one')),'app_event')
    def test_crash(self):self.fail_at(lambda:self.ev.add(('T','am_crash','ru.atlas.one:service')),'app_event')
    def test_system_ui(self):self.fail_at(lambda:self.ev.add(('T','am_anr','com.android.systemui')),'system_event')
    def test_wrong_reference(self):
        self.simulate()
        (self.o/'supervisor.json').write_text(json.dumps(dict(version=observe.VERSION,serial=observe.SERIAL,expected_sha256='0'*64,stage='complete')))
        self.assertEqual(review.check(self.o)['verdict'],'invalid')
    def test_old_run_stale(self):
        with self.assertRaisesRegex(RuntimeError,'SIGTERM'):self.simulate(lambda:observe.on_stop(signal.SIGTERM,None))
        s=json.loads((self.o/'status.json').read_text());s['status']='running'
        (self.o/'status.json').write_text(json.dumps(s))
        (self.o/'supervisor.json').write_text(json.dumps(dict(version=observe.VERSION,serial=observe.SERIAL,stage='monitoring',updated_utc=s['updated_utc'],boot_id='old host',host_pid=0,emulator_pid=0)))
        errors=review.check(self.o,self.epoch+timedelta(hours=1))['errors']
        self.assertIn('stale status',errors)
        self.assertIn('host restarted',errors)
if __name__=='__main__':unittest.main()
