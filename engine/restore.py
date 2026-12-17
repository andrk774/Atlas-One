"""Restore the engine assets only if absent from the development folder."""
from pathlib import Path
import hashlib
from zipfile import ZipFile
root=Path(__file__).resolve().parent.parent
apk=root/'Atlas-One-universal.apk'
expected=next(digest for digest,name in (
    line.split(maxsplit=1) for line in (root/'SHA256SUMS.txt').read_text().splitlines()
) if name==apk.name)
with apk.open('rb') as f:
    if hashlib.file_digest(f,'sha256').hexdigest()!=expected:
        raise ValueError('Wrong APK')
with ZipFile(apk) as z:
    for name in z.namelist():
        if name.startswith(('assets/ilspy/','assets/licenses/ilspy','assets/licenses/dotnet')):
            relative=name
        elif name.startswith('lib/') and name.rsplit('/',1)[1].startswith(('libSystem.','libmono','libatlasmanaged')):
            relative='jniLibs/'+name[4:]
        else:
            continue
        f=root/'app/src/main'/relative
        if f.exists():continue
        if not f.resolve().is_relative_to((root/'app/src/main').resolve()):raise ValueError(name)
        f.parent.mkdir(exist_ok=True,parents=True)
        with f.open('xb') as out:out.write(z.read(name))
