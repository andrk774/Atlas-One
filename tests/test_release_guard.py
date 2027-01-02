import io,unittest, tempfile
from pathlib import Path
from zipfile import ZipFile
import release_guard as g

class Release(unittest.TestCase):
    def test_channels(self):
        text='Signer #1 certificate SHA-256 digest: '+g.SIGNER
        g.verify_signer(text,'preview','')
        with self.assertRaises(ValueError):g.verify_signer(text,'stable',g.SIGNER)
        with self.assertRaises(ValueError):g.verify_signer(text,'stable','1'*64)
        g.verify_signer(text.replace(g.SIGNER,'1'*64),'stable','1'*64)
    def test_sdk37_single_signer(self):
        prefix='Number of signers: 1\n'
        cert='V3.0 Signer: certificate SHA-256 digest: '+g.SIGNER
        g.verify_signer(prefix+cert,'preview','')
        for text in [cert,prefix+cert+'\n'+cert,prefix.replace('1','2')+cert,
                     prefix+cert.replace(g.SIGNER,'0'*64),prefix+cert+'\nUnknown certificate SHA-256 digest: '+g.SIGNER]:
            with self.assertRaises(ValueError):g.verify_signer(text,'preview','')
    def test_arm(self):
        a={'lib/arm64-v8a/example.so':'aaa','assets/foo':'xyz'}
        g.parity(a,a.copy())
        with self.assertRaisesRegex(ValueError,'assets/foo'):g.parity(a,{'lib/arm64-v8a/example.so':'aaa'})
    def test_duplicates(self):
        with ZipFile(io.BytesIO(),'w') as z:
            for name in ['a','b']:z.writestr(name,b'z'*1048576)
            self.assertEqual(g.copies(z),[dict(paths=['a','b'],possible_saved_bytes=1048576)])
    def test_bom_version(self):
        with ZipFile(io.BytesIO(),'w') as z:
            component=g.bom(z,'universal')['metadata']['component']
        self.assertEqual(component['version'],'0.49.18-b32-preview')
    def test_components(self):
        expected=g.external(g.ET.parse(g.BASE/'app/src/main/AndroidManifest.xml').getroot())
        with self.assertRaisesRegex(ValueError,'UnknownService'):g.compare_components(dict(expected,UnknownService={}),expected)
    def test_translation(self):
        with tempfile.TemporaryDirectory() as tmp:
            for folder,placeholder in [('values','%d'),('values-ru','%s')]:
                d=Path(tmp,folder);d.mkdir()
                (d/'labels.xml').write_text(f'<resources><string name="count">{placeholder}</string></resources>')
            with self.assertRaisesRegex(ValueError,'labels.xml count'):g.translations(Path(tmp))
if __name__=='__main__':unittest.main()
