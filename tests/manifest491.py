"""Confirm that the actual AAPT2 output still has the reviewed Android access policy."""
import json
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from release_guard import BASE, A, compare_components, external


def tree(apk, path):
    data = subprocess.check_output(['aapt2','dump','xmltree',apk,'--file',path], text=True)
    parents = []
    root = None
    for line in data.splitlines():
        item = re.match(r'^(\s*)E: ([\w.-]+) ', line)
        if item:
            level = len(item[1])
            while parents and parents[-1][0] >= level:
                parents.pop()
            node = ET.Element(item[2])
            if parents:
                parents[-1][1].append(node)
            else:
                assert root is None
                root = node
            parents.append((level,node))
        elif line.lstrip().startswith('A: '):
            name, value = line.lstrip()[3:].split('=',1)
            name = name.split('(')[0].replace('http://schemas.android.com/apk/res/android:',A)
            node.set(name, value.split(' (Raw: ',1)[0].strip('"'))
        elif line.lstrip().startswith('T: '):
            node.text = line.lstrip()[3:].strip("'")
    return root


def check(apk):
    doc = tree(apk, 'AndroidManifest.xml')
    expected = json.loads((BASE/'tests/exported.json').read_text())
    compare_components(external(doc), expected)
    source = ET.parse(BASE/'app/src/main/AndroidManifest.xml').getroot()
    def permissions(root):
        return sorted(e.get(A+'name') for e in root if e.tag.startswith('uses-permission'))
    assert permissions(source) == permissions(doc)
    app = doc.find('application')
    assert app.get(A+'allowBackup') == 'false'
    assert all(app.get(A+flag,'false') == 'false' for flag in ('debuggable','testOnly','usesCleartextTraffic'))
    resources = subprocess.check_output(['aapt2','dump','resources',apk], text=True)
    rid = re.search(r'resource (0x[0-9a-f]+) xml/atlas_network\b',resources)
    assert rid and app.get(A+'networkSecurityConfig') == '@'+rid[1]
    net = tree(apk,'res/xml/atlas_network.xml')
    assert [e.tag for e in net] == ['base-config','domain-config']
    assert not len(net[0]) and net[0].get('cleartextTrafficPermitted') == 'false'
    assert net[1].get('cleartextTrafficPermitted') == 'true'
    assert sorted((d.tag,d.text,d.get('includeSubdomains')) for d in net[1]) == [
        ('domain','127.0.0.1','false'), ('domain','wled.local','false')]
    print(f'PASS {len(expected)} exported components with expected actions and component permissions')
    print(f'PASS {len(permissions(doc))} uses-permission entries match the source manifest')
    print('PASS backup, debugging and testOnly disabled. Cleartext exceptions limited to 127.0.0.1 and wled.local.')


if __name__ == '__main__':
    check(sys.argv[1])
