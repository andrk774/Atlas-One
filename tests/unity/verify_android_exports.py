"""Compare packaged results with Android instrumentation output and the host hashes."""
import base64
import hashlib
import re
from pathlib import Path
from zipfile import ZipFile

raw = Path('checks/device-test.log').read_text()
if 'INSTRUMENTATION_RESULT: status=PASS' not in raw:
    raise ValueError('Android run did not finish successfully')
expected = {}
for line in Path('checks/compare-android.log').read_text().splitlines():
    if line.startswith('PASS '):
        continue
    key, remainder = line.split(' ', 1)
    name, size, sha = remainder.rsplit(' ', 2)
    expected[key, name] = int(size), sha

checked = 0
for key, category in [('ProjectZIP', 'Project'), ('DemoZIP', 'Types'), ('ElfZIP', 'ELF')]:
    result = Path('Atlas-' + category + '-Result.zip')
    encoded = re.search('^INSTRUMENTATION_RESULT: ' + key + '=(.+)$', raw, re.M)
    if not encoded or base64.b64decode(encoded[1], validate=True) != result.read_bytes():
        raise ValueError(f'{result} differs from device output')
    with ZipFile(result) as archive:
        for entry in archive.infolist():
            data = archive.read(entry)
            if expected.pop((key, entry.filename)) != (len(data), hashlib.sha256(data).hexdigest()):
                raise ValueError(f'{result} mismatch in {entry.filename}')
            checked += 1
if expected or checked != 40:
    raise ValueError(f'Unexpected contents, checked {checked} files')
print(f'PASS Android output and host hashes, {checked} files')
