"""Explicit opt-in benchmark for a spare phone. No default serial or emulator."""
import subprocess as sp, time, re, json, statistics, math, argparse
from pathlib import Path
PKG='ru.atlas.one'
def stats(values):
    if len(values)<2 or min(values)<0:raise ValueError('Недостаточно замеров')
    return dict(count=len(values),median=statistics.median(values),p95=sorted(values)[math.ceil(.95*len(values))-1])
def compare(before,after):
    if before['conditions']!=after['conditions']:raise ValueError('Несовместимые условия')
    return {key:{k:after[key][k]-before[key][k] for k in ('median','p95')} for key in ('startup_ms','frames_ms','pss_kib')}
def clock(adb):
    t=time.monotonic_ns();utc=time.time_ns()
    guest=float(adb('cat','/proc/uptime').split()[0])
    return dict(utc_ns=utc,mono_ns=t,guest_s=guest,round_trip_ns=time.monotonic_ns()-t,pid=adb('pidof',PKG))
def sample(serial,iterations,out,trace=False):
    if not serial or serial.startswith('emulator-') or iterations<2:raise ValueError('Нужен отдельный физический телефон')
    out.mkdir(exist_ok=False,parents=True)
    def adb(*args):
        return sp.check_output(['adb','-s',serial,'shell',*args],text=True,timeout=90).strip()
    if adb('getprop','ro.kernel.qemu')=='1':raise RuntimeError('Эмулятор')
    build=re.search(r'versionName=(\S+)',adb('dumpsys','package',PKG))[1]
    if build not in ('0.36-preview','0.37-preview'):raise RuntimeError('Неверная версия')
    size=adb('wm','size');w,h=map(int,re.findall(r'(\d+)x(\d+)',size)[-1])
    import hashlib
    device=hashlib.sha256(serial.encode()).hexdigest()
    def conditions():return dict(device=device,system=adb('getprop','ro.build.fingerprint'),size=size,density=adb('wm','density'),brightness=adb('settings','get','system','screen_brightness'))
    config=conditions()
    samples=[];frames=[]
    for i in range(iterations):
        text=adb('am','start','-S','-W','-n',PKG+'/ru.atlas.one.Dashboard')
        start=int(re.search(r'TotalTime:\s*(\d+)',text)[1])
        time.sleep(.8)
        adb('dumpsys','gfxinfo',PKG,'reset')
        mark=clock(adb)
        for y1,y2 in [(.75,.25),(.25,.75)]:
            if PKG not in next((l for l in adb('dumpsys','window','windows').splitlines() if 'mCurrentFocus=' in l),''):
                raise RuntimeError('Фокус изменился')
            adb('input','swipe',str(w//2),str(round(y1*h)),str(w//2),str(round(y2*h)),'400')
        info=adb('dumpsys','gfxinfo',PKG,'framestats')
        block=info.split('---PROFILEDATA---')
        for part in block[1::2]:
            rows=part.strip().splitlines()
            if not rows:continue
            for line in rows[1:]:
                fields=dict(zip(rows[0].split(','),line.split(',')))
                if fields.get('Flags')=='0':
                    dt=int(fields['FrameCompleted'])-int(fields['IntendedVsync'])
                    if 0<dt<60000000000:frames.append(dt/1e6)
        pss=int(re.search(r'TOTAL(?: PSS:)?\s+(\d+)',adb('dumpsys','meminfo',PKG))[1])
        if config!=conditions():raise ValueError('Условия изменились')
        samples.append(dict(startup=start,pss=pss,mark=mark))
    report=dict(build=build,conditions=config,samples=samples,startup_ms=stats([s['startup'] for s in samples]),pss_kib=stats([s['pss'] for s in samples]),frames_ms=stats(frames))
    if trace:
        remote='/data/misc/perfetto-traces/atlas-'+str(time.time_ns())+'.perfetto-trace'
        report['before']=clock(adb)
        adb('perfetto','-o',remote,'-t','15s','-b','16mb','sched','freq','am','wm','gfx','view')
        report['after']=clock(adb)
        sp.run(['adb','-s',serial,'pull',remote,str(out/'trace.perfetto')],check=True)
        if not (out/'trace.perfetto').stat().st_size:raise IOError('Пустая трасса')
    (out/'measurements.json').write_text(json.dumps(report,indent=2))
if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('serial');p.add_argument('directory',type=Path);p.add_argument('--iterations',type=int,default=20);p.add_argument('--trace',action='store_true')
    args=p.parse_args();sample(args.serial,args.iterations,args.directory,args.trace)
