"""Offline migration rehearsal using two ephemeral keys and a disposable Android package."""
import hashlib, json, os, re, secrets, subprocess, tempfile
from pathlib import Path

def run(*cmd, env=None):
    return subprocess.check_output(cmd, env=env, text=True, stderr=subprocess.STDOUT)

def exercise(android_jar):
    with tempfile.TemporaryDirectory() as folder:
        root=Path(folder)
        pwd=dict(os.environ, TEST_PASS=secrets.token_hex(16))
        for k in ('old','new'):
            run('keytool','-genkeypair','-keyalg','RSA','-keysize','2048','-alias','fixture',
                '-keystore',str(root/k),'-dname','CN=Temporary Android QA','-storepass:env','TEST_PASS','-validity','2',env=pwd)
        def fixture(version,key):
            manifest=root/'AndroidManifest.xml'
            manifest.write_text(f'<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="ru.atlas.migrationfixture" android:versionCode="{version}" android:versionName="{version}"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/><application android:hasCode="false"/></manifest>')
            dest=root/f'{key}{version}.apk'
            run('aapt2','link','--manifest',str(manifest),'-I',android_jar,'-o',str(root/'base.apk'))
            run('apksigner','sign','--ks',str(root/key),'--ks-pass','env:TEST_PASS','--out',str(dest),str(root/'base.apk'),env=pwd)
            info=run('aapt2','dump','badging',str(dest))
            cert=run('apksigner','verify','--verbose','--print-certs',str(dest))
            return dict(package=re.search("package: name='([^']+)'",info)[1],code=int(re.search("versionCode='([0-9]+)'",info)[1]),
                signer=re.search('certificate SHA-256 digest: ([0-9a-f]+)',cert)[1])
        a,b,c=fixture(1,'old'),fixture(2,'old'),fixture(2,'new')
        assert a['package']==b['package']==c['package'] and a['code']<b['code']==c['code']
        assert a['signer']==b['signer'] and a['signer']!=c['signer']
        return dict(fixtures=[a,b,c],same_key='match',independent_key='does not match',installed=False,production_keys_used=False)
if __name__=='__main__':
    print(json.dumps(exercise(os.environ['ANDROID_JAR']),indent=2))
