import unittest, tempfile, time, zipfile, io, threading
from pathlib import Path
from test_center import movie, Sim
from features import video_info,verify_video, resolution, stream_args, image_step, condition, matches, backup, pin_matrix
from devices import Android,Problem,digest,Image
from atlas_center import Center

class FeatureTests(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory()
        self.folder=Path(self.tmp.name)
        self.sim=Sim(2)
        self.adb=Android(run=self.sim)
        self.center=Center(self.adb,self.folder)
        self.center.refresh()
        self.d,self.d2=self.center.devices.values()
        self.key=self.d['id']
        self.center.approve(self.key,True)
    def tearDown(self):
        self.center.close()
        self.tmp.cleanup()
    def call(self,op,**kw):
        return self.center.action(self.center.desktop,dict(op=op,**kw))
    def test_incomplete(self):
        p=self.folder/'partial.mp4'
        p.write_bytes(movie(2766))
        self.assertEqual(video_info(p),(2.766,72))
        with self.assertRaisesRegex(Problem,'Неполная'):verify_video(p,4)
        self.assertTrue(p.exists())
    def test_broken_mp4(self):
        p=self.folder/'broken.mp4'
        for b in (b'0000ftyp'+bytes(2100),b'abc',movie()[:-1]):
            p.write_bytes(b)
            with self.assertRaises(Problem):verify_video(p,4)
    def test_quality(self):
        self.assertEqual(resolution('Physical size: 1080x1920',1280),['--size','720x1280'])
        self.assertIn('--no-audio',stream_args({}))
        self.assertNotIn('--no-audio',stream_args(dict(sound=True)))
        with self.assertRaises(Problem):stream_args(dict(fps=99))
    def test_record_pc(self):
        calls=[]
        def capture(argv,**kwargs):
            calls.append(argv)
            self.assertEqual(kwargs['timeout'],42)
            path=Path(next(a[9:] for a in argv if a.startswith('--record=')))
            self.assertEqual(path.parent,self.folder)
            path.write_bytes(movie())
        driver=Android(run=capture,recorder="scrcpy")
        result=driver.record(self.d,self.folder,12,dict(fps=15,rate=3,size=720,sound=True))
        self.assertEqual(len(calls),1)
        args=calls[0]
        self.assertEqual(args[:3],["scrcpy","--serial",self.d['serial']])
        for opt in ['--no-audio','--no-playback','--no-control','--time-limit=12']:
            self.assertIn(opt,args)
        self.assertEqual(args[args.index('--max-fps')+1],"15")
        self.assertIn('72 кадров',result)
        self.assertFalse(driver.recording)
    def test_record_pc_failure(self):
        calls=[]
        def capture(argv,**kwargs):
            calls.append(argv)
            Path(next(a[9:] for a in argv if a.startswith('--record='))).write_bytes(movie(2480))
        driver=Android(run=capture,recorder="scrcpy")
        with self.assertRaisesRegex(Problem,'Неполная'):driver.record(self.d,self.folder,4)
        self.assertFalse(driver.recording)
        self.assertEqual(len(calls),1)
        self.assertEqual(len(list(self.folder.glob('*.mp4'))),1)
        driver.recording.add(self.key)
        with self.assertRaisesRegex(Problem,'уже идёт'):driver.record(self.d,self.folder,4)
        self.assertEqual(len(calls),1)
    def test_record_preview(self):
        ts,wide,data,w,h=time.monotonic(),False,b"test",240,480
        self.adb.frames[self.key]=(ts-1,wide,data,w,h)
        self.adb.recording.add(self.key)
        self.adb.frame(self.d,False)
        self.assertEqual(ts-1,self.adb.frames[self.key][0])
    def test_clip(self):
        self.call('clipboard',text='Пример')
        self.assertEqual(self.call('clipboard')['text'],'Пример')
        with self.assertRaises(Problem):self.call('clipboard')
        self.center.clip=('closed',0)
        with self.assertRaises(Problem):self.call('clipboard')
    def test_group(self):
        self.call('profile',id=self.key,group='Стол',star=True)
        self.assertEqual(self.call('state')['items'][0]['profile']['group'],'Стол')
        self.center.approve(self.key,False)
        with self.assertRaises(Problem):self.call('profile',id=self.key,star=True)
    def test_condition(self):
        self.assertTrue(matches(condition(dict(metric='ram',limit=70)),dict(used=70,total=100)))
        self.assertFalse(matches(condition(dict(metric='battery',limit=30,compare='le')),dict(battery=31)))
        with self.assertRaises(Problem):matches(condition(dict(metric='cpu')), {})
        with self.assertRaises(Problem):condition(dict(metric='other'))
    def test_branch(self):
        self.call('scenario',ids=[self.key],metric='battery',limit=99,steps=['shot'])
        for _ in range(100):
            if not self.center.busy:break
            time.sleep(.015)
        self.assertFalse(any('screencap' in a for a in self.sim.calls))
        self.assertIn('Пропуск',next(iter(self.center.jobs.values()))['detail'])
    def test_jobs(self):
        self.call('schedule',at=int(time.time()+50),steps=['stats'],ids=[self.key])
        self.assertTrue(len(self.center.planned)==1)
        key=next(iter(self.center.planned))
        self.call('unschedule',id=key)
        self.assertFalse(self.center.planned)
        with self.assertRaises(Problem):self.call('schedule',at=0,steps=['stats'],ids=[self.key])
    def test_runonce(self):
        self.call('schedule',at=int(time.time()+1),steps=['stats'],ids=[self.key])
        for _ in range(70):
            if (self.folder/'history.jsonl').exists():break
            time.sleep(.06)
        self.assertEqual(len(self.center.jobs),1)
        self.assertFalse(self.center.planned)
        self.assertIn('stats',(self.folder/'history.jsonl').read_text())
    def test_zip(self):
        f=self.folder/'test';f.write_bytes(b'abc')
        path=self.adb.push(self.d,f,f.name,digest(f))
        name=Path(path).name
        backup(self.adb,self.d,self.folder,[name],threading.Event())
        with zipfile.ZipFile(next(self.folder.glob('*.zip'))) as z:
            self.assertEqual(z.read('files/'+name),b'abc')
            self.assertIn(digest(f).encode(),z.read('SHA256.json'))
    @unittest.skipUnless(Image,'Optional Pillow')
    def test_compare(self):
        for color,step in [('white','reference'),('black','compare')]:
            out=io.BytesIO();Image.new('RGB',(32,32),color).save(out,'PNG');self.sim.frame=out.getvalue()
            result=image_step(self.adb,self.d,step,self.folder)
        self.assertIn('100.00%',result)
    def test_history(self):
        for n in range(65):self.center.inspect(self.key)
        self.assertEqual(len(self.call('state')['items'][0]['history']),60)
    def test_matrix(self):
        self.assertEqual(len(pin_matrix('01234567')),21)
        with self.assertRaises(Problem):pin_matrix('6553')
    def test_reconnect(self):
        self.call('connect',host='192.168.1.2:55444',reconnect=True)
        self.assertTrue(self.call('state')['retry'])
        self.call('cancelRetry')
        self.assertFalse(self.call('state')['retry'])
