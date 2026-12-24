import sys,tempfile,unittest
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[2]/'companion'))
from local_study import altitude,source_stats
from bench import stats,compare
class Experiments(unittest.TestCase):
    def test_timing(self):
        self.assertEqual(stats(range(1,21)),dict(count=20,median=10.5,p95=19))
        with self.assertRaises(ValueError):compare({'conditions':1},{'conditions':2})
    def test_altitude(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)/'track.gpx'
            for height,ascend in [(40,30),(90,80)]:
                p.write_text('<gpx><trk><trkseg><trkpt><ele>10</ele></trkpt><trkpt><ele>'+str(height)+'</ele></trkpt><trkpt><ele>10</ele></trkpt></trkseg></trk></gpx>')
                self.assertEqual(altitude(p)['ascent_m'],ascend)
            p.write_text('<gpx><trk><trkseg><trkpt/></trkseg></trk></gpx>')
            with self.assertRaises(ValueError):altitude(p)
    def test_jadx(self):
        with tempfile.TemporaryDirectory() as d:
            with self.assertRaises(ValueError):source_stats(d)
            (Path(d)/'Example.java').write_text('class Example {\n// JADX ERROR\n}\n')
            self.assertEqual(source_stats(d),{'lines':3,'errors':1})
if __name__=='__main__':unittest.main()
