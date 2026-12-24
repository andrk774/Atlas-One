from pathlib import Path
import hashlib, os, sqlite3, tempfile, unittest, zipfile, sys
sys.path.insert(0,str(Path(__file__).resolve().parents[2]/'companion'))
import safe_files as sf
class Files(unittest.TestCase):
    def setUp(self):
        tmp=tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root=Path(tmp.name)
        self.src=self.root/'тест.bin'
        self.src.write_bytes(os.urandom(400000))
    def test_tus(self):
        for lost in (10,50,95):
            journal=self.root/str(lost)
            server=bytearray()
            reached=False
            def send(method,url,headers,buf=None):
                nonlocal reached
                if method=='PATCH':
                    self.assertEqual(len(server),int(headers['Upload-Offset']))
                    server.extend(buf)
                    if not reached and len(server)==lost*4000:
                        reached=True
                        raise ConnectionResetError()
                return 204,{'tus-resumable':'1.0.0','upload-length':'400000','upload-offset':str(len(server))}
            def upload(url='https://example.invalid/uploads/one'):
                return sf.tus(self.src,url,journal,send=send,block=20000)
            with self.assertRaises(ConnectionResetError):upload()
            with self.assertRaises(ValueError):upload('https://example.invalid/uploads/two')
            self.assertEqual(upload(),400000)
            self.assertEqual(upload(),400000)
            self.assertEqual(sf.digest(self.src),hashlib.sha256(server).hexdigest())
            server.clear()
            with self.assertRaises(ValueError):upload()
    def test_dav(self):
        def send(method,url,headers,body):
            self.assertEqual(headers['If-Match'],'"v1"')
            return 412,{}
        with self.assertRaises(FileExistsError):sf.webdav_save(self.src,'https://example.invalid/path','"v1"',send)
        with self.assertRaises(ValueError):sf.webdav_save(self.src,'https://example.invalid/path','W/"v1"',send)
    def test_two_sides(self):
        dst=self.root/'copy';dst.mkdir()
        path=dst/self.src.name;path.write_bytes(b'other')
        self.assertEqual('skipped',sf.conflict(self.src,dst,'skip')[0])
        self.assertEqual('copied',sf.conflict(self.src,dst)[0])
        self.assertEqual('both changed',sf.reconcile(path,self.src,'old',dst/'out')[0])
        self.assertEqual(b'other',(dst/'out.left').read_bytes())
        self.assertEqual(sf.digest(self.src),sf.digest(dst/'out.right'))
        with self.assertRaises(InterruptedError):sf.copy_verified(self.src,dst/'abort',lambda:True)
        self.assertFalse((dst/'abort').exists())
    def test_wal(self):
        db=self.root/'data.db'
        conn=sqlite3.connect(db)
        try:
            conn.execute('pragma journal_mode=wal');conn.execute('create table t(id)')
            conn.execute('insert into t values (7)');conn.commit()
            conn.execute('insert into t values (8)')
            sf.snapshot(db,self.root/'snapshot')
            copy=sqlite3.connect(self.root/'snapshot')
            try:self.assertEqual([(7,)],copy.execute('select * from t').fetchall())
            finally:copy.close()
        finally:conn.close()
    def test_zip(self):
        file=self.root/'archive'
        for extra in ['../file','/root','A/../x','Папка/Ё','папка/Е\u0308','a\\..\\bad','path/'*65]:
            with zipfile.ZipFile(file,'w') as z:
                z.writestr('папка/ё',b'x')
                z.writestr(extra,b'y')
            with self.assertRaises(ValueError):sf.archive_audit(file)
        with zipfile.ZipFile(file,'w') as z:z.writestr('папка/ё',b'complete')
        self.assertEqual(sf.archive_audit(file),(1,8))
        with self.assertRaises(ValueError):sf.archive_audit(file,7)
        file.write_bytes(file.read_bytes()[:-20])
        with self.assertRaises(zipfile.BadZipFile):sf.archive_audit(file)
    def test_stream(self):
        import tink
        from tink import streaming_aead as streaming
        streaming.register()
        def key():
            return tink.new_keyset_handle(streaming.streaming_aead_key_templates.AES256_GCM_HKDF_1MB).primitive(streaming.StreamingAead)
        a=key()
        with self.src.open('ab') as f:
            for i in range(64):f.write(b'x'*262144)
        sha=sf.digest(self.src);out=self.root/'vault';dst=self.root/'restored'
        sf.stream_backup(self.src,out,a)
        self.assertEqual(sf.stream_backup(out,dst,a,True,sha),sha)
        wrong=self.root/'wrong'
        with self.assertRaises((tink.TinkError,IOError)):sf.stream_backup(out,wrong,key(),True,sha)
        with out.open('rb+') as f:f.truncate(out.stat().st_size-10)
        with self.assertRaises((tink.TinkError,IOError)):sf.stream_backup(out,wrong,a,True,sha)
        self.assertFalse(wrong.exists())
        self.assertEqual(sf.digest(dst),sha)
if __name__=='__main__':unittest.main()
