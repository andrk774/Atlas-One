"""Generate a disposable Android App Bundle. Compare selected APK bytes, not filenames."""
from pathlib import Path
import hashlib, itertools, json, os, subprocess as sp, tempfile, zipfile
root=Path(__file__).resolve().parents[2]
aapt=os.getenv('AAPT2','aapt2')
sdk=os.environ['ANDROID_JAR']
bundle=['java','-XX:TieredStopAtLevel=1','-XX:ActiveProcessorCount=2','-jar',os.environ['BUNDLETOOL']]
def run(*a):
    return sp.check_output(a,cwd=d,text=True)
def digest(b):return hashlib.sha256(b).digest()
with tempfile.TemporaryDirectory() as tmp:
    d=Path(tmp)
    run('javac','-d','.',root/'app/src/main/java/ru/paket/Toc.java',root/'tests/catalog37/Choose.java')
    (d/'AndroidManifest.xml').write_text('''<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example.splitprobe" android:versionCode="1"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="33"/><application android:hasCode="false" android:label="@string/name" android:icon="@drawable/icon"/></manifest>''')
    for k in ['values','values-ru','values-fr','drawable-hdpi','drawable-xxhdpi']:
        f=d/'res'/k
        f.mkdir(parents=True)
        if k.startswith('values'):(f/'strings.xml').write_text('<resources><string name="name">Probe '+k+'</string></resources>')
        else:(f/'icon.xml').write_text('<shape xmlns:android="http://schemas.android.com/apk/res/android"><solid android:color="#ff00'+('00' if k=='drawable-hdpi' else 'ff')+'"/></shape>')
    run(aapt,'compile','--dir','res','-o','res.zip')
    run(aapt,'link','--proto-format','-I',sdk,'--manifest','AndroidManifest.xml','-o','base.apk','res.zip')
    abis=['arm64-v8a','x86','x86_64']
    with zipfile.ZipFile(d/'base.apk') as src,zipfile.ZipFile(d/'base.zip','w') as out:
        for name in src.namelist():out.writestr(('manifest/' if name=='AndroidManifest.xml' else '')+name,src.read(name))
        # Resource selection only. Inert marker bytes are never loaded or installed.
        for abi in abis:out.writestr('lib/'+abi+'/libmarker.so',abi)
    run(*bundle,'build-bundle','--modules=base.zip','--output=test.aab')
    run('keytool','-genkeypair','-keystore','local.p12','-storepass','ephemeral','-keyalg','RSA','-alias','test','-dname','CN=Disposable')
    run(*bundle,'build-apks','--bundle=test.aab','--output=test.apks','--ks=local.p12','--ks-key-alias=test','--ks-pass=pass:ephemeral')
    with zipfile.ZipFile(d/'test.apks') as src:
        (d/'toc.pb').write_bytes(src.read('toc.pb'))
        for i,(abi,dpi,lang) in enumerate(itertools.product(abis,[240,480],['ru','fr'])):
            spec=dict(supportedAbis=[abi],supportedLocales=[lang],screenDensity=dpi,sdkVersion=33)
            (d/'device.json').write_text(json.dumps(spec))
            out=d/str(i)
            run(*bundle,'extract-apks','--apks=test.apks','--device-spec=device.json','--output-dir='+str(out))
            oracle=sorted(digest(f.read_bytes()) for f in out.rglob('*.apk'))
            selected=run('java','-cp','.','ru.paket.Choose','toc.pb',abi,str(dpi),lang).splitlines()
            assert len(oracle)>=4 and sorted(digest(src.read(k)) for k in selected)==oracle,(spec,selected,list(out.iterdir()))
            print(i+1,abi,dpi,lang,selected,flush=True)
