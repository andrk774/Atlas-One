import unittest
from active_metrics import parse

class ActiveMetricsTest(unittest.TestCase):
    def test_metrics(self):
        self.assertEqual(parse('TOTAL PSS:    12345  ok','Threads: 13','  level: 88\n   temperature: 339'),
                         dict(pss_kib=12345,threads=13,battery=88,temperature_c=33.9))
    def test_missing(self):
        with self.assertRaises(RuntimeError):parse('missing PSS','Threads: 13','level: 88')
    def test_medians(self):
        from active_metrics import summarize
        r=summarize([999]+list(range(30)))
        self.assertTrue(r['steady_growth'])
        self.assertEqual([r['first_five'],r['last_five']],[2,27])
        self.assertFalse(summarize([5]*30)['steady_growth'])
        self.assertEqual('unavailable',summarize([None]*30))
    def test_energy(self):
        from active_metrics import energy
        r=energy([dict(elapsed_s=0,battery=52,temperature_c=32),dict(elapsed_s=1800,battery=48,temperature_c=36)])
        self.assertEqual(r['percent_points_per_hour'],8)
    def test_page_size(self):
        import hardware
        for page,sha in [('4096','aa'),('16384','bb')]:
            with self.assertRaises(ValueError):hardware.check(page,'arm64-v8a','0.35.1-preview',[sha],'aa')
        self.assertEqual(16384,hardware.check('16384','arm64-v8a','0.35.1-preview',['aa'],'aa')['page_bytes'])
    def test_frame_gaps(self):
        from frame_compare import describe
        r=describe([0,.04,.08,.16,.2],25)
        self.assertEqual(r['estimated_missing'],1)
        self.assertEqual(r['long_gaps'],1)
        with self.assertRaises(ValueError):describe([0,.04,.06,.04,.06],25)
    def test_markers_100ms(self):
        from av_markers import on_target
        self.assertTrue(on_target([-.1,.1]))
        self.assertFalse(on_target([0,-.101]))
        self.assertFalse(on_target([.101,0]))
        self.assertFalse(on_target([0]))
