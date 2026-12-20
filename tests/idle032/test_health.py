import unittest, tempfile,json,datetime
from pathlib import Path
from health import inspect
class Health(unittest.TestCase):
    def setup_run(self,last):
        tmp=tempfile.TemporaryDirectory();self.addCleanup(tmp.cleanup)
        folder=Path(tmp.name)
        def iso(n):return datetime.datetime.fromtimestamp(n,datetime.timezone.utc).isoformat()
        (folder/'supervisor.json').write_text(json.dumps(dict(stage='monitoring',updated_utc=iso(last),boot_id='boot1')))
        (folder/'status.json').write_text(json.dumps(dict(status='running',samples=2,updated_utc=iso(last))))
        (folder/'samples.csv').write_text('utc,elapsed_s,pid,pss_kib,error\n'+iso(0)+',0,1,2000,\n'+iso(last)+','+str(last)+',1,2100,\n')
        return folder
    def test_stale(self):
        self.assertIn('Статус устарел',inspect(self.setup_run(120),301,'boot1')['issues'])
    def test_newhost(self):
        self.assertIn('Загрузка среды изменилась или не установлена',inspect(self.setup_run(120),120,'boot2')['issues'])
    def test_gap(self):
        self.assertEqual(1,inspect(self.setup_run(181),181,'boot1')['continuous_samples'])
    def test_live(self):
        self.assertFalse(inspect(self.setup_run(120),120,'boot1')['issues'])
