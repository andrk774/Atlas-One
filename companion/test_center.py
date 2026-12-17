"""Offline checks. Uses a simulated ADB executable. No connected devices."""
import contextlib
import json
from pathlib import Path
import re
import tempfile
import time
import unittest
import zipfile

from devices import Android, Problem, parse_devices, parse_events, plan
from atlas_center import Center

STATS="""  level: 76
  temperature: 314
MemTotal:  8388608 kB
MemAvailable:  2097152 kB
  19% TOTAL: 14% user + 5% kernel
"""
LOG="""12-16 09:34:15.010  1234  1235 I am_anr  : [0,2037,com.android.systemui,987,Sensitive detail]
12-16 09:35:15.010  1234  1235 I am_crash: [0,2012,ru.atlas.one,0,Error,Private data]
"""
MODELS=['Pixel 8','Galaxy S24','Redmi Note 13','HONOR 90','realme 12','Huawei P40']
def movie(ms=12000):
    import struct
    def box(name,value):return struct.pack('>I',len(value)+8)+name+value
    h=box(b'mdhd',bytes(12)+struct.pack('>II',1000,ms))
    v=box(b'hdlr',bytes(8)+b'vide')
    count=box(b'stsz',bytes(8)+struct.pack('>I',72))
    inner=box(b'mdia',h+v+box(b'minf',box(b'stbl',count)))
    return box(b'moov',box(b'trak',inner))+box(b'mdat',bytes(1920))

class Sim:
    def __init__(self,count=3):
        self.count=count
        self.calls=[]
        self.data={}
        self.gone=set()
        self.stop_on=None
        self.fail_install=set()
        self.frame=b""
    def __call__(self,args,timeout=0,binary=False):
        self.calls.append(args)
        if args[1]=='devices':
            return 'List of devices attached\n'+'\n'.join(
                f'lab-{i} device product:test model:{MODELS[(i-1)%6].replace(" ","_")} transport_id:{i}'
                for i in range(1,self.count+1) if i not in self.gone)
        if args[1]=='connect':return 'connected to demo'
        assert args[1]=='-t'
        n=int(args[2]);params=args[3:];cmd=' '.join(params)
        if params[0]=='reverse':return "host-1 tcp:8765 tcp:8765"
        if cmd.startswith('shell dumpsys battery'):return STATS
        if params[0]=='logcat':return LOG
        if params[0]=='install':
            if n in self.fail_install:raise Problem('INSTALL_FAILED_UPDATE_INCOMPATIBLE')
            return 'Success'
        if cmd.startswith('exec-out screencap'):return self.frame
        if cmd.startswith('shell input '):return ''
        if cmd.startswith('shell mkdir ') or cmd.startswith('shell test -f'):return ''
        if cmd.startswith('shell if [ -d'):return '\n'.join(name.split('/')[-1] for dev,name in self.data if dev==n)
        if params[0]=='push':self.data[n,params[2]]=Path(params[1]).read_bytes();return ''
        if params[0]=='pull':Path(params[2]).write_bytes(self.data[n,params[1]]);return ''
        if cmd.startswith('shell sha256sum'):
            import hashlib
            return hashlib.sha256(self.data[n,params[-1]]).hexdigest()+'  file'
        if cmd=='shell wm size':return 'Physical size: 1080x1920'
        if cmd.startswith('shell screenrecord'):
            self.data[n,params[-1]]=movie();return ''
        if cmd=='shell pm list instrumentation':return 'instrumentation:ru.demo.tests/ru.demo.Runner (target=ru.demo)'
        if cmd.startswith('shell am instrument'):return 'OK (2 tests)'
        if cmd.startswith('shell pm list packages'):return 'package:ru.atlas.one'
        if cmd.startswith('shell cmd package resolve-activity'):return 'priority=0\nru.atlas.one/.Dashboard'
        if cmd.startswith('shell am start'):
            assert params[-2:]==['-n','ru.atlas.one/.Dashboard']
            return 'Status: ok\nTotalTime: 450'
        if cmd=='shell dumpsys activity activities':return ' mResumedActivity: ActivityRecord{aaa u0 ru.atlas.one/.Dashboard t2}'
        raise AssertionError(cmd)

class Unit(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory()
        self.root=Path(self.temp.name)
        self.sim=Sim()
        self.dev=Android(run=self.sim)
        self.c=Center(self.dev,self.root)
        self.admin=self.c.desktop
        self.c.refresh()
        self.a,self.b,self.z=list(self.c.devices)
        self.allow(self.a);self.allow(self.b)
    def tearDown(self):
        self.c.close();self.temp.cleanup()
    def call(self,op,**kw):
        return self.c.action(self.admin,dict(op=op,**kw))
    def allow(self,k):
        self.call('allow',id=k,enabled=True)
    def wait(self):
        for _ in range(200):
            if all(j['status'] not in ('active','queued') for j in self.c.jobs.values()):break
            time.sleep(.015)
        return [j['status'] for j in self.c.jobs.values()]
    def test_only_approved(self):
        with self.assertRaises(Problem):self.call('metrics',id=self.z)
        with self.assertRaises(Problem):self.c.action('bad',{'op':'state'})
        self.sim.gone.add(1);self.c.refresh();self.sim.gone.clear();self.c.refresh()
        with self.assertRaises(Problem):self.c.enabled(self.a)
    def test_unauthorized_devices(self):
        result=parse_devices('a unauthorized transport_id:11\nb offline transport_id:12\nc device')
        self.assertEqual([r['state'] for r in result.values()],['unauthorized','offline','old'])
    def test_wifi(self):
        self.dev.connect('192.168.12.1:9922')
        for invalid in ('127.0.0.1:1234','example.com:5555','8.8.8.8:3333','192.168.0.8','10.0.0.2:0','10.0.1.2:90;ls'):
            with self.assertRaises(Problem):self.dev.connect(invalid)
    def test_passcode(self):
        code=self.call('pair',id=self.a)['pin']
        session=self.c.login(code)['token']
        with self.assertRaises(Problem):self.c.login(code)
        with self.assertRaises(Problem):self.c.action(session,{'op':'allow','id':self.z,'enabled':True})
        self.assertEqual(len(self.c.action(session,{'op':'state'})['items']),2)
        self.call('unpair')
        with self.assertRaises(Problem):self.c.admin(session)
    def test_expiry(self):
        pin=self.call('pair',id=self.a)['pin'];self.c.pair['end']=0
        with self.assertRaises(Problem):self.c.login(pin)
    def test_stats_and_log(self):
        data=self.call('metrics',id=self.a)
        self.assertEqual((data['cpu'],data['battery'],data['temp'],data['used']),(19,76,31.4,6144))
        self.call('metrics',id=self.a)
        self.assertEqual(len(self.c.seen),2)
        self.assertNotIn('Sensitive',str(self.c.events))
        self.assertEqual(parse_events(LOG)[1]['kind'],'Сбой')
    def test_scenario_and_save(self):
        p=dict(steps=['launch','check','test','events','stats'],package='ru.atlas.one',runner='ru.demo.tests/ru.demo.Runner')
        self.call('remember',**p);self.assertEqual(self.call('restore')['steps'],p['steps'])
        self.call('scenario',ids=[self.a,self.b],**p)
        self.assertEqual(self.wait(),['ok','ok'])
        report=(self.root/self.call('export')['name']).read_text()
        self.assertNotIn(self.admin,report)
        self.assertIn('450 мс',report)
    def test_no_generic_commands(self):
        for p in (dict(steps=['shell']),dict(steps=['launch'],package='app.example;ls'),dict(steps=['test'],runner='a.x/; ls'),dict(steps=['wait'],delay=0)):
            with self.assertRaises(Problem):plan(p)
        with self.assertRaises(Problem):self.call('input',id=self.a,key='other')
        with self.assertRaises(Problem):self.call('input',id=self.a,key='tap',points=[0,0])
    def test_input_coordinates(self):
        self.dev.frames[self.a]=(time.monotonic(),True,b'',480,854)
        self.call('input',id=self.a,key='tap',points=[10000,10000])
        self.assertEqual(self.sim.calls[-1][-2:],['479','853'])
        self.call('input',id=self.a,key='swipe',points=[0,0,5000,5000],ms=290)
        self.assertEqual(self.sim.calls[-1][-1],'290')
        with self.assertRaises(Problem):self.call('input',id=self.a,key='tap',points=[-1,99999])
    def test_installs_independent(self):
        p=self.root/'fixture.apk'
        with zipfile.ZipFile(p,'w') as z:z.writestr('AndroidManifest.xml',b'demo')
        self.sim.fail_install.add(2)
        self.c.submit({'op':'install','ids':[self.a,self.b]},p)
        self.assertEqual(self.wait(),['ok','error']);self.assertFalse(p.exists())
        self.assertFalse(any('uninstall' in args for args in self.sim.calls))
    def test_files(self):
        from devices import digest
        p=self.root/'out';p.write_bytes(b'hello')
        self.c.submit({'op':'push','name':'note.txt','ids':[self.a],'digest':digest(p)},p)
        self.assertEqual(self.wait(),['ok'])
        name=self.call('files',id=self.a)['files'][0]
        self.call('copy',ids=[self.b],source=self.a,name=name)
        self.assertEqual(self.wait(),['ok','ok'])
        self.call('save',ids=[self.a],source=self.a,name=name)
        self.assertEqual(self.wait(),['ok']*3)
        self.assertEqual(next(self.root.glob('*.txt')).read_bytes(),b'hello')
        with self.assertRaises(Problem):self.dev.pull(self.c.devices[self.a],'../bad',p)
    def test_disconnect_revokes_session(self):
        session=self.c.login(self.call('pair',id=self.a)['pin'])['token']
        self.sim.gone.add(1)
        with self.assertRaises(Problem):self.c.action(session,dict(op='state'))
        self.assertFalse(self.c.sessions)
        self.assertNotIn(self.a,self.c.allowed)
    def test_scenario_imports_events(self):
        self.call('scenario',ids=[self.a],steps=['events','events'])
        self.assertEqual(self.wait(),['ok'])
        results=[e for e in self.c.events if e['status']=='error']
        self.assertEqual(len(results),2)
        self.assertTrue(any('ANR' in e['title'] for e in results))
    def test_reject_large_batch(self):
        with self.assertRaises(Problem):self.call('shot',ids=[str(i) for i in range(26)])
        self.assertFalse(self.c.jobs)
    def test_record(self):
        self.call('record',ids=[self.a],seconds=12)
        self.assertEqual(self.wait(),['ok']);self.assertTrue(list(self.root.glob('*.mp4')))
    def test_fail_fast(self):
        self.call('scenario',ids=[self.b],package='absent.app',steps=['launch','shot'])
        self.assertEqual(self.wait(),['error'])
        self.assertFalse(any('screencap' in args for args in self.sim.calls))
    def test_cancel(self):
        self.call('scenario',ids=[self.a],steps=['wait','shot'],delay=60)
        self.call('stop',id=next(iter(self.c.jobs)))
        self.assertEqual(self.wait(),['stopped'])
    def test_not_apk(self):
        p=self.root/'bad.apk';p.write_bytes(b'demo')
        with self.assertRaises(Problem):self.c.submit({'op':'install','ids':[self.a]},p)
        self.assertFalse(self.c.busy)

if __name__=='__main__':unittest.main()
