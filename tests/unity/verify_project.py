"""Reproduce the split demo and check exact recovery from the provided synthetic input."""
from pathlib import Path
import hashlib
import csv, io, sys, zipfile

def split():
    with zipfile.ZipFile('Atlas-Project-Demo.zip') as z:
        for archive,backup in (('Atlas-Build-Demo.zip',False),('Atlas-Backup-Demo.zip',True)):
            with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as result:
                for n in z.namelist():
                    if (n.startswith('Backup/') or n.endswith('.cpp')) == backup:
                        result.writestr(n,z.read(n))

def verify():
    with zipfile.ZipFile('Atlas-Project-Demo.zip') as demo, zipfile.ZipFile('Atlas-Project-Result.zip') as result:
        assert result.testzip() is None
        files=result.namelist()
        assert len(files)==len({n.casefold() for n in files})
        assert all('..' not in n.split('/') and not n.startswith('/') for n in files)
        count=0
        for path in demo.namelist():
            if path.startswith('Backup/'):
                assert demo.read(path)==result.read('UnityProject/'+path[7:]),path
                count+=1
        assert count==10
        assert result.read('UnityProject/Assets/Recovered/Beacon.cs')==Path('tests/unity/Beacon.cs').read_bytes()
        assert 'Подлинный комментарий' in result.read('UnityProject/Assets/Scripts/Notes.cs').decode()
        assert len([f for f in files if f.startswith('UnityProject/')])==11
        assert not any(f.startswith('UnityProject/') and f.endswith(('.dll','.exe','.so','.cpp')) for f in files)
        def table(name):
            return list(csv.reader(io.StringIO(result.read(name).decode('utf-8-sig')),delimiter='\t'))[1:]
        verified=0
        for status,origin,name,checksum in table('INDEX.tsv'):
            if name and checksum.startswith('SHA-256 '):
                assert hashlib.sha256(result.read(name)).hexdigest()==checksum[8:],name
                verified+=1
        links=table('LINKS.tsv')
        assert len(links)==2 and all(s=='Найден' and 'UnityProject/'+dst in files for s,src,guid,dst in links)
        methods=table('Analysis/IL2CPP/1/Methods.tsv')
        assert len(methods)==14 and len([m for m in methods if m[4]])==11
        assert result.read('Analysis/ARM64/Module1.cs')==Path('checks/Estimates.cs').read_bytes()
        print('PASS 10 backup files and 1 embedded source byte identical, comment intact, 2 GUID references, 11/14 methods,',verified,'checked hashes')
if __name__=='__main__':
    if '--split' in sys.argv:split()
    verify()
