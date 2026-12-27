"""Cloud lifetime tests. No emulators, APKs or real sleeping."""
import json, shutil, tempfile
from pathlib import Path
from datetime import timedelta
from unittest import TestCase
from unittest.mock import patch
import launch, review, standalone, assess_idle, test_idle


class Recovery(TestCase):
    def setUp(self):
        self.f = f = test_idle.Tests()
        f.setUp()
        self.addCleanup(f.doCleanups)
        self.out = f.o
        # Abrupt host loss: no signal handler and no final state commit.
        def stop():
            if f.sec > 62040:
                raise SystemExit('host lost')
        with self.assertRaises(SystemExit):
            f.simulate(stop)
        data = json.loads((f.o/'status.json').read_text())
        data.update(status='running', updated_utc=(f.epoch+timedelta(seconds=62042)).isoformat())
        data.pop('reason')
        (f.o/'status.json').write_text(json.dumps(data))
        meta = dict(version=launch.VERSION,version_code=launch.VERSION_CODE,format=3,stage='monitoring',
                    serial=launch.SERIAL,avd=launch.AVD,source_sha256=review.EXPECTED,
                    expected_sha256=review.EXPECTED,boot_id='boot-1',host_pid=7,emulator_pid=8,
                    observer_pid=data['observer_pid'],updated_utc=(f.epoch+timedelta(seconds=62041)).isoformat())
        (f.o/'supervisor.json').write_text(json.dumps(meta))
        with (f.o/'heartbeat.jsonl').open('w') as h:
            for sec in range(0,62042,25):
                beat=dict(meta,monotonic_s=sec,updated_utc=(f.epoch+timedelta(seconds=sec)).isoformat(),
                          emulator_exit=None,observer_exit=None,samples=min(517,1+sec//120))
                print(json.dumps(beat),file=h)
        with patch('review.boot_id',return_value='boot-2'),patch('review.alive',return_value=False):
            self.audit = assess_idle.assess(f.o)
        strict=self.audit['strict_audit']
        self.assertEqual((strict['confirmed_samples'],strict['elapsed_s']),(518,62040))
        self.assertTrue(strict['checkpoint_ok'])
        self.assertIn('host restarted',strict['errors'])
        self.assertEqual(self.audit['app_idle'],'invalid')

    def decision(self,**kwargs):
        return standalone.recovery_decision(self.audit,**kwargs)

    def test_new_boot_allows_one_separate_attempt_only(self):
        self.assertEqual(self.decision(),'new_attempt')
        self.assertEqual(self.decision(used=True),'limit')

    def test_never_retry_same_boot_or_complete(self):
        strict=self.audit['strict_audit']
        strict['errors'].remove('host restarted')
        self.assertEqual(self.decision(),'leave')
        strict['errors'].append('host restarted')
        strict['status_recorded']='complete'
        self.assertEqual(self.decision(),'leave')

    def test_do_not_conceal_test_failures(self):
        strict=self.audit['strict_audit']
        for e in ['failed boot','app event','checkpoint mismatch','observation gap','wrong version']:
            strict['errors'].append(e)
            self.assertEqual(self.decision(),'reject')
            strict['errors'].pop()
        strict['not_foreground']=1
        self.assertEqual(self.decision(),'reject')

    def test_boot_failure_can_only_retry_validated_scope(self):
        self.audit['strict_audit']['errors'].append('failed boot')
        self.audit.update(scope='app_only_after_failed_boot',pre_install_stabilization_s=131)
        self.assertEqual(self.decision(),'new_attempt')
        self.audit['pre_install_stabilization_s']=115
        self.assertEqual(self.decision(),'reject')

    def test_stale_status_does_not_hide_boot_scope(self):
        strict=self.audit['strict_audit']
        strict['errors'].append('failed boot')
        with patch('review.check',return_value=strict),patch('assess_idle.audited_baseline',return_value=131):
            result=assess_idle.assess(self.out)
        self.assertEqual(result['app_idle'],'invalid')
        self.assertEqual(result['scope'],'app_only_after_failed_boot')
        self.assertEqual(result['pre_install_stabilization_s'],131)

    def test_recovery_keeps_logs_and_starts_only_once(self):
        source=self.out
        name='run-20261224T000000Z'
        with tempfile.TemporaryDirectory() as d:
            root=Path(d)
            (root/'soak').mkdir()
            prior=root/'soak'/name
            shutil.copytree(source,prior)
            original={p.name:p.read_bytes() for p in prior.iterdir()}
            fresh=root/'soak'/'run-20261225T000000Z'
            def simulated_start(**kw):
                fresh.mkdir()
                self.assertFalse((fresh/'samples.csv').exists())
                return fresh
            with patch('launch.ROOT',root),patch('launch.ref_hash',return_value=review.EXPECTED), \
                patch('standalone.PINNED_SHA256',review.EXPECTED),patch('review.boot_id',return_value='boot-2'), \
                patch('review.alive',return_value=False),patch('standalone.start',side_effect=simulated_start) as start:
                self.assertEqual(standalone.recover_once(name)['action'],'started')
                self.assertEqual(standalone.recover_once(name)['action'],'limit')
                self.assertEqual(start.call_count,1)
                self.assertEqual(original,{p.name:p.read_bytes() for p in prior.iterdir()})
                with self.assertRaises(ValueError):
                    standalone.recover_once('../'+name)
