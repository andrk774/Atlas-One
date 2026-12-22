"""Read-only, foreground activity profile on an explicitly selected device. No screenshots, file names or process logs."""
import argparse,csv,datetime,json,re,statistics,subprocess,time
from pathlib import Path

def parse(mem,stat,bat):
    def take(pattern,text):
        m=re.search(pattern,text,re.MULTILINE)
        if not m:raise RuntimeError("missing metric "+pattern)
        return int(m[1])
    return dict(pss_kib=take(r"^\s*TOTAL(?: PSS:)?\s+(\d+)\b",mem),
                threads=take(r"^Threads:\s*(\d+)",stat),battery=take(r"^\s*level:\s*(\d+)",bat),
                temperature_c=take(r"^\s*temperature:\s*(-?\d+)",bat)/10)

def summarize(values):
    if not values or any(x is None for x in values):return "unavailable"
    if len(values)<30:raise ValueError("Недостаточно циклов")
    windows=[statistics.median(values[i:i+5]) for i in range(len(values)-30,len(values),5)]
    return dict(first=values[0],last=values[-1],maximum=max(values),median_change=windows[-1]-windows[0],
        first_five=windows[0],last_five=windows[-1],medians=windows,
        steady_growth=all(y>x for x,y in zip(windows,windows[1:])))

def energy(rows):
    elapsed=rows[-1]["elapsed_s"]-rows[0]["elapsed_s"]
    if elapsed<=0:raise ValueError("Проверьте длительность")
    return dict(seconds=elapsed,percent_points_per_hour=round(3600*(rows[0]["battery"]-rows[-1]["battery"])/elapsed,3),
                peak_c=max(r["temperature_c"] for r in rows))

def collect(args):
    def shell(cmd):
        s=subprocess.check_output([args.adb,'-s',args.serial,'shell',cmd],text=True,timeout=45)
        return s.strip()
    package="ru.atlas.one"
    args.out.mkdir(parents=True,exist_ok=False)
    version=re.search(r'versionName=(\S+)',shell('dumpsys package '+package))
    if not version or version[1]!=args.version:raise RuntimeError('Version mismatch')
    if shell('getprop ro.kernel.qemu')=='1':raise ValueError('Use a physical phone')
    first=shell('pidof '+package)
    if not first.isdigit():raise RuntimeError('Expected one foreground process')
    rows=[];start=time.monotonic()
    for step in range(31):
        if step and args.mode!="cycles":time.sleep(args.interval)
        elif step:input(f'Цикл {step}/30. Откройте камеру, плеер, файлы, вернитесь на главный экран и нажмите Enter. ')
        if shell('pidof '+package)!=first:raise RuntimeError('Process changed')
        row=parse(shell('dumpsys meminfo '+first),shell('cat /proc/'+first+'/status'),shell('dumpsys battery'))
        fd=shell('ls /proc/'+first+'/fd 2>/dev/null | wc -l')
        row.update(step=step,pid=first,elapsed_s=round(time.monotonic()-start,2),
                   utc=datetime.datetime.now(datetime.timezone.utc).isoformat(),
                   fd_count=int(fd) if fd.isdigit() and int(fd)>0 else None)
        rows.append(row)
        with (args.out/'active.csv').open('a',newline='') as dest:
            writer=csv.DictWriter(dest,fieldnames=row)
            if not step:writer.writeheader()
            writer.writerow(row)
    summary={'count':len(rows),'version':version[1],'pid':first}
    for k in ['pss_kib','threads','fd_count','temperature_c','battery']:
        xs=[r[k] for r in rows]
        summary[k]=summarize(xs)
    summary["energy"]=energy(rows)
    summary["mode"]=args.mode
    (args.out/'metrics.json').write_text(json.dumps(summary,indent=2))

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('serial')
    p.add_argument('out',type=Path)
    p.add_argument('--version',default='0.32.1-preview')
    p.add_argument('--mode',choices=['cycles','idle','recording','playback'],default='cycles')
    p.add_argument('--interval',type=int,default=60,choices=range(10,601),metavar='SECONDS')
    p.add_argument('--adb' ,default='adb')
    collect(p.parse_args())
