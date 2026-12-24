"""Synthetic records only. These tests never start Android."""
import json
from pathlib import Path
import tempfile
import unittest
from uuid import UUID

import cold_report


class BootReport(unittest.TestCase):
    def setUp(self):
        work = tempfile.TemporaryDirectory()
        self.addCleanup(work.cleanup)
        self.root = Path(work.name)
        for number in range(1,5):
            folder = self.root/str(number)
            folder.mkdir()
            (folder/'supervisor.json').write_text(json.dumps(dict(
                stage='boot_passed', acceleration='kvm', boot_verdict='passed',
                guest_boot_id=str(UUID(int=number)), boot_anr=False)))
            for tag in cold_report.CHECKS:
                (folder/(tag+'.log')).write_text('boot_completed')
                (folder/(tag+'-focus.log')).write_text('mCurrentFocus=Window{123 Home}\nPID 42\n')

    def test_four_distinct(self):
        self.assertTrue(cold_report.audit(self.root)[0])

    def test_duplicate(self):
        (self.root/'4/supervisor.json').write_bytes((self.root/'1/supervisor.json').read_bytes())
        self.assertFalse(cold_report.audit(self.root)[0])

    def test_pid_change(self):
        (self.root/'3/settling-1-focus.log').write_text('mCurrentFocus=Window{123 Home}\nPID 52\n')
        self.assertFalse(cold_report.audit(self.root)[0])

    def test_anr_in_log_even_if_header_passes(self):
        (self.root/'2/before-install.log').write_text('am_anr: com.android.systemui')
        self.assertFalse(cold_report.audit(self.root)[0])

    def test_missing_record(self):
        (self.root/'4/initial.log').rename(self.root/'4/none')
        self.assertFalse(cold_report.audit(self.root)[0])
