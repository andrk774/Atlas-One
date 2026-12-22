import csv
from datetime import datetime, timedelta, timezone
import json
from pathlib import Path
import tempfile
import unittest

from soak_report import validate


class ObservationTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.start = datetime(2026, 1, 1, tzinfo=timezone.utc)
        self.now = self.start+timedelta(days=1)
        self.sha = '1'*64
        self.status = dict(package='ru.atlas.one', status='complete', target_s=86400,
                           interval_s=120, pid='7', events=[], emulator=True,
                           elapsed_s=86400, max_gap_s=120, samples=721, missed=0,
                           updated_utc=self.now.isoformat(), started_utc=self.start.isoformat(),
                           expected_sha256=self.sha, sha256=self.sha, final_sha256=self.sha,
                           first_pss_kib=4000, last_pss_kib=4720, max_pss_kib=4720)
        self.rows = [dict(utc=(self.start+timedelta(seconds=120*i)).isoformat(),
                          elapsed_s=120*i, pid='7', pss_kib=4000+i, error='',
                          new_app_anr=0, new_app_crash=0) for i in range(721)]

    def check(self):
        (self.root/'status.json').write_text(json.dumps(self.status))
        with (self.root/'samples.csv').open('w', newline='') as f:
            writer = csv.DictWriter(f, fieldnames=self.rows[0].keys())
            writer.writeheader()
            writer.writerows(self.rows)
        return validate(self.root, self.sha, self.now)[0]

    def test_terminal_in_future(self):
        self.now -= timedelta(hours=1)
        self.assertTrue(self.check())

    def test_missing_utc_day(self):
        self.rows[-1]['utc']=(self.now-timedelta(seconds=1)).isoformat()
        self.assertTrue(self.check())

    def test_zero_process(self):
        self.status['pid']='0'
        for r in self.rows:r['pid']='0'
        self.assertTrue(self.check())

    def test_truncated_csv(self):
        self.check()
        file=self.root/'samples.csv'
        file.write_bytes(file.read_bytes().rstrip(b'\r\n'))
        self.assertTrue(validate(self.root,self.sha,self.now)[0])

    def test_fresh_status_does_not_mask_stale_sample(self):
        self.rows=self.rows[:1]
        self.status.update(samples=1,elapsed_s=0,max_gap_s=0,last_pss_kib=4000,max_pss_kib=4000,
                           status='running',updated_utc=(self.start+timedelta(seconds=190)).isoformat())
        self.now=self.start+timedelta(seconds=191)
        self.assertIn('нет свежих замеров',self.check())

    def test_legacy_status_keeps_start_evidence(self):
        for key in ('package','expected_sha256','final_sha256'):
            self.status.pop(key)
        self.rows=self.rows[:9]
        self.status.update(samples=9,elapsed_s=960,status='running',
                           updated_utc=self.rows[-1]['utc'],last_pss_kib=4008,max_pss_kib=4008)
        self.assertTrue(self.check())
        errors,summary=validate(self.root,self.sha,self.now)
        self.assertEqual('interrupted',summary['effective_status'])
        self.assertEqual(712,summary['remaining_samples'])
        self.assertTrue(summary['initial_sha256_matches'])
        self.assertIsNone(summary['final_sha256_matches'])
        self.assertIn('нет свежих замеров',errors)

    def test_matching(self):
        self.assertEqual([], self.check())

    def test_wrong_hash(self):
        self.status['final_sha256'] = '0'*64
        self.assertIn('SHA-256 не подтверждён', self.check())

    def test_missing_sample(self):
        del self.rows[250]
        self.assertIn('разрыв наблюдения', self.check())

    def test_stale(self):
        self.rows = self.rows[:1]
        self.status.pop('final_sha256')
        self.status.update(samples=1, elapsed_s=0, max_gap_s=0, last_pss_kib=4000, max_pss_kib=4000)
        self.status.update(status='running', updated_utc=self.start.isoformat())
        self.now = self.start
        self.assertEqual(['прогон не завершён'], self.check())
        self.now += timedelta(seconds=181)
        self.assertIn('нет свежих замеров', self.check())

    def test_bad_sample(self):
        self.rows[5].update(pid='8', new_app_anr=1, error='timeout')
        self.assertEqual(3, len(self.check()))

    def test_bad_pss(self):
        self.rows[550]['pss_kib'] = 9900
        self.assertIn('ошибка PSS', self.check())

    def test_clock_jump(self):
        self.rows[550]['utc'] = self.now.isoformat()
        self.assertIn('расхождение времени UTC и таймера', self.check())

    def test_early_exit(self):
        self.rows[-1]['elapsed_s'] = 86399
        self.status['elapsed_s'] = 86399
        self.assertTrue(self.check())

    def test_subprocess(self):
        self.status['events'] = [['01-02 00:00:00','am_crash','ru.atlas.one:recorder']]
        self.assertIn('сбой или ANR приложения', self.check())


if __name__ == '__main__':
    unittest.main()
