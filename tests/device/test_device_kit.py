"""Offline regression tests for the phone-side checklist helpers."""
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
import shutil
import transfer_check
import trends
class KitTests(unittest.TestCase):
    def setUp(self):
        d=TemporaryDirectory()
        self.addCleanup(d.cleanup)
        self.folder=Path(d.name)
    def test_copy(self):
        a=self.folder/'a';b=self.folder/'b'
        self.assertEqual(len(transfer_check.create(a)),4)
        shutil.copytree(a,b)
        self.assertEqual(transfer_check.compare(a,b),dict(total=4,missing=[],extra=[],changed=[]))
        (b/'заметка.txt').write_bytes(b'altered')
        (b/'проверка.bin').rename(b/'other')
        self.assertEqual(transfer_check.compare(a,b),dict(total=4,missing=['проверка.bin'],extra=['other'],changed=['заметка.txt']))
        with self.assertRaises(FileExistsError):transfer_check.create(a)
        with self.assertRaises(ValueError):transfer_check.compare(a,a)
    def test_symlink(self):
        a=self.folder/'folder';a.mkdir()
        (a/'file').symlink_to('does-not-exist')
        with self.assertRaises(ValueError):transfer_check.paths(a)
    def test_memory(self):
        f=self.folder/'samples.csv'
        rows='pid,pss_kib,battery_temperature_c,battery_percent,error\n'+''.join(f'101,{n},27.1,97,\n' for n in range(100,110))
        f.write_text(rows)
        self.assertEqual(trends.describe(self.folder)['median_change_kib'],5)
        f.write_text(rows+'102,220,27.1,97,\n')
        self.assertNotIn('median_change_kib',trends.describe(self.folder))
if __name__=='__main__':unittest.main()
