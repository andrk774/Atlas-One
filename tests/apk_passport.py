"""Read-only APK comparison. Use with two builds from the same source zip."""
from pathlib import Path
import argparse,csv,hashlib,re,subprocess,sys,zipfile
def digest(path):
    with path.open('rb') as inp:return hashlib.file_digest(inp,'sha256').hexdigest()
def inspect(path):
    badging=subprocess.check_output(['aapt2','dump','badging',path],text=True)
    pkg,code,name=re.search("package: name='([^']+)' versionCode='([0-9]+)' versionName='([^']+)'",badging).groups()
    output=subprocess.check_output(['apksigner','verify','--verbose','--print-certs',path],text=True)
    signers=re.findall(r'Signer #\d+ certificate SHA-256 digest: ([a-f0-9]{64})',output)
    if not signers:raise ValueError('Нет проверенной подписи')
    with zipfile.ZipFile(path) as z:
        abis=sorted({n.split('/')[1] for n in z.namelist() if n.startswith('lib/') and n.endswith('.so')})
        dex=hashlib.sha256()
        for n in sorted(z.namelist()):
            if re.fullmatch(r'classes\d*\.dex',n):dex.update(z.read(n))
    return dict(apk=path.name,package=pkg,version=name,versionCode=code,abi=', '.join(abis),bytes=path.stat().st_size,
                sha256=digest(path),signer=' '.join(sorted(signers)),dex=dex.hexdigest())
def main():
    p=argparse.ArgumentParser();p.add_argument('source',type=Path);p.add_argument('apk',type=Path,nargs=2)
    args=p.parse_args()
    a,b=[inspect(x) for x in args.apk]
    source=digest(args.source)
    same=a['signer']==b['signer']
    for row in (a,b):
        row.update(source_zip_sha256=source,signature_status='Совпадает' if same else 'Разные подписи. Обычное обновление несовместимо')
    w=csv.DictWriter(sys.stdout,fieldnames=a.keys(),delimiter=';')
    w.writeheader();w.writerows((a,b))
    if not same or any(a[k]!=b[k] for k in ['package','version','versionCode','dex']):sys.exit(1)
if __name__=='__main__':main()
