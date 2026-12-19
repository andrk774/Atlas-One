"""Independent heartbeat and last continuous sample prefix, also for aborted runs."""
import datetime as dt, json, csv, os, shutil, time
from pathlib import Path

def timestamp(v):
    d=dt.datetime.fromisoformat(v)
    if d.utcoffset() is None: raise ValueError('UTC required')
    return d.timestamp()

def heartbeat(folder,stage,emulator,observer):
    return dict(utc=dt.datetime.now(dt.timezone.utc).isoformat(),monotonic=time.monotonic(),
        stage=stage,free_bytes=shutil.disk_usage(folder).free,
        emulator='not_started' if emulator is None else emulator.poll() if emulator.poll()!=None else 'alive',
        observer='not_started' if observer is None else observer.poll() if observer.poll()!=None else 'alive',
        host_boot=Path('/proc/sys/kernel/random/boot_id').read_text().strip())

def inspect(folder, clock=None, boot=None):
    now=clock if clock is not None else time.time()
    boot=boot or Path('/proc/sys/kernel/random/boot_id').read_text().strip()
    issues=[]
    def read(name):
        try:
            o=json.loads((folder/name).read_text())
            if isinstance(o,dict):return o
        except (ValueError,OSError):pass
        issues.append(name+' недоступен')
        return {}
    status=read('status.json')
    supervisor=read('supervisor.json')
    last=None
    n=0
    try:
        with (folder/'samples.csv').open(newline='') as stream:
            for i,r in enumerate(csv.DictReader(stream)):
                t=timestamp(r['utc'])
                e=float(r['elapsed_s'])
                if i==0:first=t;pid=r['pid']
                if (not r['pid'] or r['pid']!=pid or r['error'] or int(r['pss_kib'])<=0
                    or not abs(e-i*120)<=60.1 or not abs(t-first-e)<=1
                    or (last and not (0<e-last[0]<=180 and 0<t-last[1]<=180))):
                    issues.append('Нарушена непрерывность в строке '+str(i+1));break
                last=e,t,r['utc'];n+=1
    except (OSError,TypeError,ValueError,KeyError,csv.Error):
        issues.append('Нет таблицы или повреждён замер')
    if not n or n!=status.get('samples'):issues.append('Число замеров не подтверждено')
    if status.get('status')!='complete':
        if boot!=supervisor.get('boot_id'):issues.append('Загрузка среды изменилась или не установлена')
        if not last or not 0<=now-last[1]<=180:issues.append('Нет свежего замера')
        for doc,limit,label in [(status,180,'Статус'),(supervisor,90,'Наблюдатель')]:
            try:fresh=0<=now-timestamp(doc['updated_utc'])<=limit
            except (ValueError,TypeError,KeyError):fresh=False
            if not fresh:issues.append(label+' устарел')
        if status.get('status')!='running' or supervisor.get('stage')!='monitoring':
            issues.append(status.get('reason') or supervisor.get('reason') or 'Наблюдение не идёт')
    elif not last or last[0]<86400 or n!=721:issues.append('Сутки не подтверждены')
    return dict(continuous_samples=n,continuous_s=last[0] if last else None,
                through_utc=last[2] if last else None,issues=issues,
                recorded_reason=status.get('reason') or supervisor.get('reason') or 'Причина остановки не указана')
if __name__=='__main__':
    import sys
    print(json.dumps(inspect(Path(sys.argv[1])),ensure_ascii=False,indent=2))
