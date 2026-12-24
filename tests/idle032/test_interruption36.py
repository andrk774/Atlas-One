"""Regression at the old nine-sample boundary. No device or wall-clock delays."""
import json
import signal
import unittest
from datetime import timedelta
from unittest.mock import patch
import launch
import observe
import review
import test_idle


class Boundary(unittest.TestCase):
    def setUp(self):
        self.runner = test_idle.Tests()
        self.runner.setUp()
        self.addCleanup(self.runner.doCleanups)

    def interrupt(self):
        def stop():
            if self.runner.sec > 960:
                observe.on_stop(signal.SIGTERM, None)
        with self.assertRaisesRegex(RuntimeError, 'SIGTERM'):
            self.runner.simulate(stop)
        status = self.runner.o / 'status.json'
        return status, json.loads(status.read_text())

    def test_term_after_sample_nine_records_interruption(self):
        _, state = self.interrupt()
        self.assertEqual((state['samples'], state['elapsed_s'], state['status']),
                         (9, 960, 'interrupted'))
        self.assertIn('SIGTERM', state['reason'])
        reviewed = review.check(self.runner.o)
        self.assertEqual(reviewed['confirmed_samples'], 9)
        self.assertTrue(reviewed['checkpoint_ok'])
        self.assertEqual(reviewed['verdict'], 'invalid')

    def test_disappeared_process_invalidates_even_fresh_status(self):
        path, s = self.interrupt()
        s.update(status='running')
        s.pop('reason')
        path.write_text(json.dumps(s))
        meta = dict(version=observe.VERSION, format=3, version_code=launch.VERSION_CODE,
                    stage='monitoring', updated_utc=s['updated_utc'], boot_id=review.boot_id(),
                    host_pid=11, emulator_pid=12, observer_pid=s['observer_pid'],
                    serial=launch.SERIAL, source_sha256=observe.EXPECTED,
                    expected_sha256=observe.EXPECTED)
        (self.runner.o/'supervisor.json').write_text(json.dumps(meta))
        beat=dict(meta, monotonic_s=975, observer_exit=None, emulator_exit=None)
        (self.runner.o/'heartbeat.jsonl').write_text(json.dumps(beat)+'\n')
        with patch('review.alive', side_effect=lambda pid, name: name!='observe.py'):
            report = review.check(self.runner.o, self.runner.epoch + timedelta(seconds=976))
        self.assertEqual(report['errors'], ['missing observe.py'])
        self.assertEqual(report['effective_status'], 'interrupted')
        self.assertEqual(report['verdict'], 'invalid')

    def test_software_start_uses_current_distribution(self):
        self.assertEqual(launch.DEFAULT_ROOT.name, 'Atlas-One-0391-Dist')
        self.assertEqual(launch.VERSION, '0.39.1-preview')
