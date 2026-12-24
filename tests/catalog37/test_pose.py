import sys,unittest,struct,json,math
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[2]/'companion'))
from pose_probe import joints
from gem import make
class Pose(unittest.TestCase):
    def test_angles(self):
        points=[None]*25
        for i in (11,12):
            points[i]=(i,0,1);points[i+2]=(i,1,1);points[i+4]=(i+1,1,1);points[i+12]=(i,2,1)
        last=joints(points)
        self.assertEqual(last,(0,90,0,90))
        self.assertEqual(last,joints([],last))
        points[11]=(11,0,.1)
        self.assertEqual(last,joints(points,last))
    def test_geometry(self):
        glb=make()
        magic,ver,n,length,t=struct.unpack_from('<4sIII4s',glb)
        self.assertEqual((magic,ver,n,t),(b'glTF',2,len(glb),b'JSON'))
        spec=json.loads(glb[20:20+length])
        self.assertEqual(spec['buffers'][0]['byteLength'],len(glb)-28-length)
        floats=list(struct.iter_unpack('<3f',glb[28+length:]))
        for x,y,z in floats:self.assertAlmostEqual(1,math.sqrt(x*x+y*y+z*z),places=6)
        for i in range(0,24,3):
            a,b,c=floats[i:i+3];normal=floats[i+24]
            u=[x-y for x,y in zip(b,a)];v=[x-y for x,y in zip(c,a)]
            self.assertGreater(sum((u[j-2]*v[j-1]-u[j-1]*v[j-2])*normal[j] for j in range(3)),0)
if __name__=='__main__':unittest.main()
