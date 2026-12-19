import unittest
from active_metrics import parse

class ActiveMetricsTest(unittest.TestCase):
    def test_metrics(self):
        self.assertEqual(parse('TOTAL PSS:    12345  ok','Threads: 13','  level: 88\n   temperature: 339'),
                         dict(pss_kib=12345,threads=13,battery=88,temperature_c=33.9))
    def test_missing(self):
        with self.assertRaises(RuntimeError):parse('missing PSS','Threads: 13','level: 88')
