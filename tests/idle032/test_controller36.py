"""Use controlled ADB responses and fake time. Never talk to an emulator."""
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch, Mock
import preparation
import standalone


class Controller(unittest.TestCase):
    def test_no_tty_retry_only_before_install_and_recheck(self):
        seen=[]
        dialog='mCurrentFocus=Window{1234 u0 Application Not Responding: com.android.systemui}'
        def adb(*args,**opts):
            seen.append(args)
            if args[1].startswith('pm path'):return ''
            if args[1].startswith('dumpsys'):
                if ('shell','input','tap','45','60') in seen:return 'mCurrentFocus=Window{77 u0 launcher}'
                return dialog
            if args[1]=='uiautomator':
                self.assertTrue(args[-1].startswith('/data/local/tmp/atlas0391-dialog-'))
                return 'UI hierarchy dumped'
            if args[1]=='cat':
                if args[2].endswith('-0.xml'):return ''
                return '<hierarchy><node package="android" resource-id="android:id/aerr_wait" enabled="true" bounds="[20,40][70,80]"/></hierarchy>'
            if args[1]=='input':return ''
            self.fail(args)
        with tempfile.TemporaryDirectory() as tmp,patch.object(preparation.time,'sleep'):
            initial='12-24 08:41:31.257 1844 1868 I am_anr  : [0,2032,com.android.systemui,123,executing service]'
            result=preparation.settle(Path(tmp),adb,Mock(),initial,'2032')
            self.assertEqual(result,['12-24 08:41:31.257','am_anr','com.android.systemui'])
            self.assertEqual(seen.count(('shell','input','tap','45','60')),1)
            self.assertTrue((Path(tmp)/'dialog-error-0.log').exists())

    def test_no_interaction_on_an_installed_app(self):
        p=Mock(return_value='package:/app/base.apk')
        with self.assertRaisesRegex(RuntimeError,'nonempty'):
            preparation.settle(Path('.'),p,Mock(),'12-24 08:41:31.257 I am_anr : [0,2032,com.android.systemui,123,system]','2032')
        self.assertEqual(p.call_count,1)

    def test_mismatched_pinned_hash_never_launches(self):
        with patch.object(standalone.launch,'ref_hash',return_value='1'*64),patch('subprocess.Popen') as spawn:
            with self.assertRaisesRegex(ValueError,'expected local universal APK 0.39.1'):standalone.start()
            spawn.assert_not_called()

    def test_session_and_new_directory(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            def simulate(*args,**kw):
                self.assertTrue(kw['start_new_session'])
                self.assertEqual(kw['env']['ATLAS_APP_AFTER_BOOT'],'0')
                self.assertEqual(kw['umask'],0o077)
                d=root/'soak/run-new'
                d.mkdir()
                (d/'supervisor.json').write_text(json.dumps(dict(host_pid=88,stage='booting')))
                return Mock(pid=88,poll=Mock(return_value=None))
            with patch.multiple(standalone.launch,ROOT=root,ref_hash=lambda:standalone.PINNED_SHA256),patch('subprocess.Popen',side_effect=simulate):
                self.assertEqual(standalone.start(),root/'soak/run-new')
