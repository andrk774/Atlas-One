"""Only synthetic clocks, synthetic ADB data and temporary log files. No Android process."""
import contextlib
import csv
from datetime import timedelta
import io
import json
import os
import unittest
from unittest.mock import patch, Mock

import launch
import observe
import review
import service
import test_idle


class Reliability(unittest.TestCase):
    def setUp(self):
        runner = test_idle.Tests()
        runner.setUp()
        self.addCleanup(runner.doCleanups)
        self.runlog = runner
        self.out = runner.o
        self.status = self.out / 'status.json'
        self.control = self.out / 'supervisor.json'
        self.beats = self.out / 'heartbeat.jsonl'
        self.csv = self.out / 'samples.csv'
        self.epoch = runner.epoch
        locks = contextlib.ExitStack()
        self.addCleanup(locks.close)
        locks.enter_context(patch.dict(os.environ, ATLAS_SUPERVISOR_PID=str(os.getppid())))
        for target in ('subprocess.run', 'subprocess.Popen', 'launch.phone'):
            locks.enter_context(patch(target, side_effect=AssertionError('external command forbidden')))

    def complete(self):
        self.runlog.simulate()
        state = json.loads(self.status.read_text())
        meta = dict(version=observe.VERSION,serial=launch.SERIAL, format=3, version_code=launch.VERSION_CODE,
                    source_sha256=observe.EXPECTED,final_source_sha256=observe.EXPECTED, expected_sha256=observe.EXPECTED,
                    boot_id='simulated-a', host_pid=7, observer_pid=state['observer_pid'],
                    emulator_pid=8, stage='complete')
        self.control.write_text(json.dumps(meta))
        with self.beats.open('w') as stream:
            for i in list(range(0, 86400, 25)) + [86401]:
                done = i > 86400
                beat = dict(meta, monotonic_s=i, updated_utc=(self.epoch + timedelta(seconds=i)).isoformat(),
                            stage='complete' if done else 'monitoring', observer_exit=0 if done else None,
                            emulator_exit=None, samples=min(721, 1 + i//120))
                print(json.dumps(beat), file=stream)

    def alter(self, p, **fields):
        data = json.loads(p.read_text())
        data.update(fields)
        p.write_text(json.dumps(data))

    def report(self):
        return review.check(self.out)

    def reject(self, reason):
        result = self.report()
        self.assertEqual(result['verdict'], 'invalid')
        self.assertIn(reason, result['errors'])
        return result

    # Use the same complete synthetic run and alter only its final heartbeat.
    def terminal(self,**fields):
        self.complete()
        lines=self.beats.read_text().splitlines()
        end=json.loads(lines[-1])
        end.update(fields)
        lines[-1]=json.dumps(end)
        self.beats.write_text('\n'.join(lines)+'\n')

    def test_terminal_before_last_sample(self):
        self.terminal(updated_utc=(self.epoch+timedelta(seconds=86390)).isoformat())
        self.reject('incomplete supervisor history')

    def test_terminal_monotonic_gap(self):
        self.terminal(monotonic_s=87000)
        self.reject('incomplete supervisor history')

    def test_terminal_wrong_worker(self):
        self.terminal(observer_pid=987654)
        self.reject('no terminal heartbeat')

    def test_full_day_simulated(self):
        self.complete()
        result = self.report()
        self.assertEqual(result['errors'], [])
        self.assertEqual(result['verdict'], 'complete')
        self.assertEqual((result['confirmed_samples'], result['elapsed_s']), (721, 86400))
        self.assertEqual(result['remaining_samples'], 0)

    def test_missing_last_hash(self):
        self.complete()
        self.alter(self.status, final_sha256=None)
        self.reject('final signature or supervisor')

    def test_damaged_end(self):
        self.complete()
        lines = self.csv.read_bytes().splitlines(keepends=True)
        self.csv.write_bytes(b''.join(lines[:67]) + lines[67][:12])
        result = self.reject('incomplete last CSV line')
        self.assertEqual((result['confirmed_samples'], result['elapsed_s'], result['remaining_samples']),
                         (66, 7800, 655))

    def test_lost_point_does_not_join_runs(self):
        self.complete()
        lines = self.csv.read_bytes().splitlines(keepends=True)
        self.csv.write_bytes(b''.join(lines[:67]+lines[68:]))
        result = self.reject('schedule drift')
        self.assertEqual(result['confirmed_samples'], 66)

    def test_corrupt_status(self):
        self.complete()
        self.status.write_text('{')
        self.reject('missing or corrupt status.json')

    def test_mixed_boot_ids(self):
        self.complete()
        self.beats.write_text(self.beats.read_text().replace('simulated-a', 'other', 1))
        self.reject('different supervisor or boot')

    def test_no_heartbeat_after_success(self):
        self.complete()
        self.beats.write_text('')
        self.reject('no terminal heartbeat')

    def test_missing_heartbeats(self):
        self.complete()
        a = self.beats.read_text().splitlines(keepends=True)
        self.beats.write_text(''.join(a[:200]+a[210:]))
        self.reject('supervisor gap')

    def test_lost_parent(self):
        with patch('observe.os.getppid', return_value=-1):
            with self.assertRaisesRegex(RuntimeError, 'supervisor disappeared'):
                self.runlog.simulate()
        self.assertEqual(json.loads(self.status.read_text())['status'], 'interrupted')

    def test_disk_and_emulator_guard(self):
        record = dict(results_free=10**9, scratch_free=10**9, emulator_exit=None,
                      updated_utc=self.epoch.isoformat(), monotonic_s=0)
        launch.guard(record, None)
        for key,value,reason in [('results_free',0,'results disk'),('scratch_free',0,'emulator disk'),
                                 ('emulator_exit',-9,'emulator exited')]:
            with self.subTest(key=key), self.assertRaisesRegex(RuntimeError,reason):
                launch.guard(dict(record,**{key:value}),None)
        wall = (self.epoch + timedelta(seconds=500)).isoformat()
        with self.assertRaisesRegex(RuntimeError, 'supervisor gap'):
            launch.guard(dict(record, updated_utc=wall, monotonic_s=25), record)

    def test_supervisor_diagnostics(self):
        meta = dict(stage='monitoring', boot_id='test', host_pid=1, updated_utc=self.epoch.isoformat())
        worker = Mock()
        worker.poll.return_value = -9
        self.status.write_text('{"samples":66}')
        with patch.object(launch, 'SCRATCH', self.out):
            launch.heartbeat(self.out, meta, None, worker)
        rec = json.loads(self.beats.read_text())
        self.assertEqual((rec['observer_exit'],rec['samples']), (-9,66))
        self.assertGreater(rec['results_free'],0)

    def test_stage_failure_without_csv(self):
        self.control.write_text(json.dumps(dict(stage='failed',reason='no space left')))
        result = self.reject('no space left')
        self.assertEqual(result['confirmed_samples'], 0)
        self.assertIsNone(result['elapsed_s'])

    def test_write_interruption_preserves_status(self):
        launch.write(self.status, {'samples':66})
        with patch('launch.os.fsync', side_effect=OSError('no space left')):
            with self.assertRaises(OSError):
                launch.write(self.status, {'samples':67})
        self.assertEqual(json.loads(self.status.read_text()), {'samples':66})

    def test_service_dry_run(self):
        with contextlib.redirect_stdout(io.StringIO()) as output:
            service.main([])
        self.assertIn('DRY RUN',output.getvalue())
        self.assertIn('--property=Restart=no', service.command())
        self.assertIn('--what=sleep:idle',service.command())

    def test_recomputed_gaps_match_csv(self):
        advances=iter([.0006,.0032])
        def drift():
            if self.runlog.sec >= 120:
                self.runlog.sleep(next(advances,0))
        self.runlog.simulate(drift)
        s=json.loads(self.status.read_text())
        with self.csv.open() as f:
            rows=list(csv.DictReader(f))
        elapsed = [float(r['elapsed_s']) for r in rows]
        utc = [review.dt(r['utc']) for r in rows]
        self.assertEqual(s['max_gap_s'],round(max(b-a for a,b in zip(elapsed,elapsed[1:])),3))
        self.assertEqual(s['max_wall_gap_s'],round(max((b-a).total_seconds() for a,b in zip(utc,utc[1:])),3))

    def test_missing_tail_with_new_status(self):
        self.complete()
        lines=self.csv.read_bytes().splitlines(keepends=True)
        self.csv.write_bytes(b''.join(lines[:67]))
        self.alter(self.status,status='running',samples=66,elapsed_s=7800,wall_s=7800,
                   updated_utc=review.datetime.now(review.timezone.utc).isoformat())
        result = self.reject('stale sample')
        self.assertEqual(result['effective_status'], 'interrupted')
        self.assertEqual(result['status_recorded'], 'running')

    def test_signal_hangup(self):
        with self.assertRaisesRegex(RuntimeError, 'SIGHUP'):
            self.runlog.simulate(lambda:observe.on_stop(observe.signal.SIGHUP, None))
        self.assertEqual(json.loads(self.status.read_text())['status'], 'interrupted')

    def test_saved_output_independent_of_terminal(self):
        # Only exercise the log wrapper. No SDK call or connection to a device.
        attempt = self.out / 'isolated'
        def record(*_):
            launch.log('synthetic test')
            return 0
        with patch.object(launch,'monitor',side_effect=record):
            self.assertEqual(launch.start(attempt), 0)
            with self.assertRaises(FileExistsError):
                launch.start(attempt)
        self.assertIn('synthetic test', (attempt/'launch.log').read_text())

    def test_boundary(self):
        observe.sample_gap(1,180,180,0,0)
        for elapsed,utc in [(180.001,180),(180,180.001),(0,0)]:
            with self.assertRaisesRegex(ValueError, 'observation_gap'):
                observe.sample_gap(1,elapsed,utc,0,0)


if __name__ == '__main__':
    unittest.main()
