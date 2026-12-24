"""Optional Atlas PC utilities. No background work, implicit replacement or stored credentials."""
from pathlib import Path, PurePosixPath
import contextlib, hashlib, http.client, os, re, sqlite3, tempfile, urllib.parse, zipfile, json, unicodedata
BLOCK=256*1024

def digest(file):
    with Path(file).open('rb') as f:return hashlib.file_digest(f,'sha256').hexdigest()

@contextlib.contextmanager
def stage(dest):
    dest=Path(dest)
    if dest.exists():raise FileExistsError(str(dest))
    with tempfile.TemporaryDirectory(dir=dest.parent) as d:
        f=Path(d)/'part'
        yield f
        # Create-if-absent even if the destination appeared during validation.
        os.link(f,dest)

def copy_verified(source,dest,cancel=lambda:False):
    with stage(dest) as tmp:
        before=digest(source)
        with open(source,'rb') as inp,tmp.open('xb') as out:
            while block:=inp.read(BLOCK):
                if cancel():raise InterruptedError()
                out.write(block)
        if before!=digest(tmp) or before!=digest(source):raise ValueError("Источник изменился")
        if cancel():raise InterruptedError()
    return before

def conflict(source,directory,policy='rename'):
    src=Path(source)
    dst=Path(directory)/src.name
    if dst.exists():
        if digest(dst)==digest(src):return 'identical',dst
        if policy=='skip':return 'skipped',dst
        if policy!='rename':raise ValueError("Выберите rename или skip")
        for n in range(1,10001):
            dst=Path(directory)/(src.stem+f' ({n})'+src.suffix)
            if not dst.exists():break
        else:raise FileExistsError()
    copy_verified(src,dst)
    return 'copied',dst

def reconcile(left,right,base,output):
    """Three-way, export a new reconciled file or both versions without changing either replica."""
    a,b=digest(left),digest(right)
    if a!=b and base not in (a,b):
        return 'both changed',copy_verified(left,str(output)+'.left'),copy_verified(right,str(output)+'.right')
    chosen=right if a==base else left
    return 'same' if a==b else 'one changed',copy_verified(chosen,output)

def archive_audit(file,limit=1024**3):
    seen=set()
    total=0
    with zipfile.ZipFile(file) as z:
        if len(z.infolist())>50000:raise ValueError('Слишком много записей')
        for entry in z.infolist():
            name=unicodedata.normalize('NFC',entry.filename).replace('\\','/').rstrip('/')
            parts=name.split('/')
            if (len(parts)>64 or any(not p or p in ('.','..') or ':' in p for p in parts) or
                name.casefold() in seen or (entry.external_attr>>16)&0o170000==0o120000):
                raise ValueError('Недопустимый путь или повтор')
            seen.add(name.casefold())
            if total+entry.file_size>limit:raise ValueError('Превышен лимит распаковки')
            with z.open(entry) as data:
                while b:=data.read(BLOCK):
                    total+=len(b)
                    if total>limit:raise ValueError('Превышен лимит распаковки')
    return len(seen),total

def snapshot(db,dest):
    if not Path(db).is_file():raise FileNotFoundError()
    with stage(dest) as tmp:
        with contextlib.closing(sqlite3.connect(Path(db).resolve().as_uri()+'?mode=ro',uri=True)) as src,contextlib.closing(sqlite3.connect(tmp)) as target:
            src.backup(target,pages=128)
            target.execute('PRAGMA trusted_schema=OFF')
            if target.execute('PRAGMA integrity_check').fetchall()!=[('ok',)]:raise ValueError("Нарушена целостность")
            target.execute('PRAGMA journal_mode=DELETE')
    return digest(dest)

def request(method,url,headers,body=None):
    u=urllib.parse.urlsplit(url)
    if u.scheme!='https' or not u.hostname or u.username is not None or u.fragment:raise ValueError("Нужен HTTPS без логина и фрагмента")
    c=http.client.HTTPSConnection(u.hostname,u.port,timeout=30)
    try:
        c.request(method,urllib.parse.urlunsplit(('','',u.path or '/',u.query,'')),body,headers)
        r=c.getresponse()
        return r.status,{k.lower():v for k,v in r.getheaders()}
    finally:c.close()

def webdav_save(file,url,etag,send=request):
    if not re.fullmatch(r'"[^"\x00-\x20\x7f]*"',etag):raise ValueError('Нужен строгий ETag')
    with open(file,'rb') as body:
        status,_=send('PUT',url,{'If-Match':etag,'Content-Length':str(os.fstat(body.fileno()).st_size)},body)
    if status==412:raise FileExistsError("Версия изменилась. Сохраните отдельную копию.")
    if status not in (200,201,204):raise IOError(f'HTTP {status}')

def tus(file,url,journal,send=request,block=BLOCK,cancel=lambda:False):
    """Send to explicitly provisioned empty tus URL, continuing only our recorded upload."""
    path=Path(journal);size=os.path.getsize(file)
    if not 0<block<=4*1024*1024:raise ValueError()
    identity={'url_hash':hashlib.sha256(url.encode()).hexdigest(),'file_hash':digest(file),'size':size}
    if not path.exists():
        with stage(path) as tmp:tmp.write_text(json.dumps(dict(identity,at=0,until=0)))
    info=json.loads(path.read_text())
    if any(info[k]!=v for k,v in identity.items()):raise ValueError('Сменился адрес или файл')
    def record(at,until):
        with tempfile.TemporaryDirectory(dir=path.parent) as d:
            f=Path(d)/'checkpoint'
            f.write_text(json.dumps(dict(identity,at=at,until=until)))
            os.replace(f,path)
    headers={'Tus-Resumable':'1.0.0'}
    status,h=send('HEAD',url,headers)
    if status not in (200,204) or h.get('tus-resumable')!='1.0.0' or int(h['upload-length'])!=size:raise IOError("Сервер не подтвердил загрузку")
    start=int(h['upload-offset'])
    if not 0<=info['at']<=start<=info['until']<=size:raise ValueError('Смещение не подтверждено')
    with open(file,'rb') as inp:
        inp.seek(start)
        while start<size:
            if cancel():raise InterruptedError()
            buf=inp.read(min(block,size-start))
            if not buf:raise EOFError()
            end=start+len(buf)
            record(start,end)
            code,res=send('PATCH',url,{**headers,'Upload-Offset':str(start),'Content-Type':'application/offset+octet-stream'},buf)
            if code!=204 or res.get('tus-resumable')!='1.0.0' or int(res.get('upload-offset','-1'))!=end:raise IOError(f'Смещение не подтверждено • HTTP {code}')
            record(end,end)
            start=end
    if digest(file)!=identity['file_hash']:raise ValueError('Содержимое изменилось')
    return start

def stream_backup(source,target,primitive,restore=False,expected=None):
    """Tink Streaming AEAD experiment. Key management stays with the caller."""
    aad=b'Atlas-PC-v1'
    if restore and not expected:raise ValueError('Укажите SHA-256 исходного файла')
    with stage(target) as tmp:
        with open(source,'rb') as src,tmp.open('xb') as dst:
            reader=primitive.new_decrypting_stream(src,aad) if restore else src
            writer=dst if restore else primitive.new_encrypting_stream(dst,aad)
            with reader,writer:
                while chunk:=reader.read(BLOCK):writer.write(chunk)
        if restore and expected!=digest(tmp):raise ValueError('Несовпадение содержимого')
    return digest(target)

if __name__=='__main__':
    import argparse
    cli=argparse.ArgumentParser(description='Атлас One · локальные операции с проверкой')
    sub=cli.add_subparsers(required=True)
    for command,func,args in [('zip',archive_audit,['file']),('sqlite',snapshot,['db','dest']),('copy',conflict,['source','directory']),('reconcile',reconcile,['left','right','base','output']),('tus',tus,['file','url','journal']),('webdav',webdav_save,['file','url','etag'])]:
        p=sub.add_parser(command)
        for key in args:p.add_argument(key)
        p.set_defaults(action=func)
    opts=vars(cli.parse_args());action=opts.pop('action')
    print(action(**opts))
