"""Build two isolated resource-only APKs and compare aapt2 logical strings and permissions."""
import tempfile,subprocess as sp,os
from pathlib import Path
aapt=os.getenv('AAPT2','aapt2')
def make(root,text):
    root.mkdir()
    manifest='<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="com.example.letters"><uses-permission android:name="android.permission.CAMERA"/><application android:hasCode="false" android:label="@string/title"/></manifest>'
    (root/'AndroidManifest.xml').write_text(manifest)
    for folder,title in [('values',text),('values-ru','Контроль')]:
        path=root/'res'/folder;path.mkdir(parents=True)
        (path/'strings.xml').write_text('<resources><string name="title">'+title+'</string><string name="other">Kept</string></resources>')
    def run(*args):return sp.check_output([aapt,*args],cwd=root,text=True)
    run('compile','--dir','res','-o','res.zip')
    run('link','-I',os.environ['ANDROID_JAR'],'--manifest','AndroidManifest.xml','-o','base.apk','res.zip')
    return run('dump','resources','base.apk'),run('dump','permissions','base.apk'),run('dump','xmltree','--file','AndroidManifest.xml','base.apk')
with tempfile.TemporaryDirectory() as folder:
    a=make(Path(folder)/'a','Original')
    b=make(Path(folder)/'b','Edited')
    assert 'Original' in a[0] and 'Контроль' in a[0] and 'Kept' in a[0] and 'android.permission.CAMERA' in a[1]
    assert a[0].replace('Original','Edited')==b[0] and a[1:]==b[1:]
    print('PASS one logical string changed. Other locales, permissions and manifest references unchanged.')
