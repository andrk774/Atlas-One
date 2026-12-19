"""Generate neutral test files in a new directory or compare two local, read-only copies."""
import argparse,hashlib,json,os,stat,sys
from pathlib import Path
def paths(folder):
    if not folder.is_dir() or folder.is_symlink():raise ValueError("Expected a local directory")
    manifest={}
    def failed(exc):raise exc
    for directory,folders,files in os.walk(folder,onerror=failed,followlinks=False):
        for name in folders+files:
            item=Path(directory)/name
            if item.is_symlink():raise ValueError("Refuse symbolic links")
            attr=item.stat()
            if stat.S_ISDIR(attr.st_mode):continue
            if not stat.S_ISREG(attr.st_mode):raise ValueError("Unsupported file")
            with item.open('rb') as fd:digest=hashlib.file_digest(fd,'sha256').hexdigest()
            if item.stat().st_mtime_ns!=attr.st_mtime_ns:raise ValueError("File changed while reading")
            manifest[item.relative_to(folder).as_posix()]=[attr.st_size,digest]
    if not manifest:raise ValueError("Empty fixture")
    return manifest
def compare(a,b):
    if a.resolve()==b.resolve():raise ValueError("Choose two different snapshots")
    x,y=paths(a),paths(b)
    return {'total':len(x),'missing':sorted(x.keys()-y.keys()),'extra':sorted(y.keys()-x.keys()),
            'changed':sorted(k for k in x.keys() & y.keys() if x[k]!=y[k])}
def create(path):
    path.mkdir(exist_ok=False)
    sub=path/'Длинное имя с пробелами'
    sub.mkdir()
    (sub/'пустой.txt').write_bytes(b'')
    for parent in [path,sub]:(parent/'заметка.txt').write_text('Атлас One 0.28 '+parent.name,encoding='utf-8')
    with (path/'проверка.bin').open('xb') as f:
        for i in range(128):f.write(hashlib.shake_256(str(i).encode()).digest(65536))
    return paths(path)
if __name__=='__main__':
    p=argparse.ArgumentParser()
    p.add_argument('source',type=Path)
    p.add_argument('received',type=Path,nargs='?')
    p.add_argument('--create',action='store_true')
    args=p.parse_args()
    if args.create==(args.received is not None):p.error("Use --create DIR or SOURCE RECEIVED")
    result=create(args.source) if args.create else compare(args.source,args.received)
    print(json.dumps(result,ensure_ascii=False,indent=2))
    if not args.create:sys.exit(int(any(result[k] for k in ('missing','extra','changed'))))
