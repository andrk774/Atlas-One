import unittest
import numpy as np
from gallery_diff import delta
class GalleryTest(unittest.TestCase):
    def test_button_displacement(self):
        a=np.zeros((120,100,3),dtype=np.uint8);b=a.copy()
        a[20:55,10:90]=220;b[23:58,10:90]=220
        self.assertEqual('review',delta(a,b)[0])
        self.assertEqual('ok',delta(a,a)[0])
    def test_mask(self):
        a=np.zeros((120,100,3),dtype=np.uint8);b=a.copy()
        b[:10]=240;self.assertEqual('ok',delta(a,b,[(0,0,100,10)])[0])
        self.assertEqual('geometry',delta(a,b[:50])[0])
