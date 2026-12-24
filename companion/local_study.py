"""Offline PC experiments using the user's recordings, GPX tracks and optional speech models."""
from pathlib import Path
from math import isfinite
from xml.etree import ElementTree as ET
import argparse,contextlib,json,subprocess as sp,time,wave,resource,tempfile
from safe_files import stage

def altitude(source):
    if Path(source).stat().st_size>16*1024**2:raise ValueError("Слишком большой GPX")
    root=ET.parse(source).getroot()
    gain=loss=0.
    segments=root.findall('.//{*}trkseg')
    total=0
    for seg in segments:
        prev=None
        for item in seg.findall('{*}trkpt'):
            value=item.findtext('{*}ele')
            if value is None or not isfinite(float(value)):raise ValueError('Нет полной высоты трека')
            h=float(value)
            if prev is not None:
                gain+=max(h-prev,0)
                loss+=max(prev-h,0)
                total+=1
            prev=h
    if not total:raise ValueError("Нет маршрута")
    return dict(ascent_m=gain,descent_m=loss)

def source_stats(path):
    result=dict(lines=0,errors=0)
    for file in Path(path).rglob('*.java'):
        with file.open(encoding='utf8',errors='replace') as f:
            for line in f:
                result['lines']+=1
                if any(t in line for t in ('JADX ERROR','Method not decompiled','JADX WARN')):result['errors']+=1
    if not result['lines']:raise ValueError("Пустой результат")
    return result

def audio_duration(file):
    with wave.open(str(file),'rb') as f:
        if (f.getnchannels(),f.getsampwidth(),f.getframerate())!=(1,2,16000):
            raise ValueError("Нужен моно PCM 16 бит 16 кГц")
        seconds=f.getnframes()/16000
        if not 0<seconds<=600:raise ValueError('Допустимо до 10 минут')
        return seconds

def vosk_dictate(file,model):
    if not Path(model).is_dir():raise ValueError("Нужна распакованная локальная модель")
    duration=audio_duration(file)
    import vosk
    vosk.SetLogLevel(-1)
    engine=vosk.KaldiRecognizer(vosk.Model(str(model)),16000)
    out=[]
    with wave.open(str(file),'rb') as f:
        while block:=f.readframes(4000):
            if engine.AcceptWaveform(block):out.append(json.loads(engine.Result())['text'])
    out.append(json.loads(engine.FinalResult())['text'])
    return dict(text=" ".join(out).strip(),seconds=duration)

def whisper(file,model,output):
    duration=audio_duration(file)
    if not Path(model).is_file():raise ValueError('Выберите модель whisper.cpp')
    start=time.monotonic()
    with stage(output) as tmp:
        with tempfile.TemporaryDirectory() as d:
            stem=Path(d)/'transcript'
            sp.run(['whisper-cli','-m',str(Path(model).resolve()),'-f',str(Path(file).resolve()),'-l','auto',
                    '-osrt','-of',str(stem),'-np'],check=True,stdout=sp.DEVNULL,timeout=1800)
            result=stem.with_suffix('.srt').read_text(encoding='utf8')
            if '-->' not in result:raise ValueError('Нет временных меток речи')
            tmp.write_text(result,encoding='utf8')
    return dict(seconds=duration,elapsed_s=time.monotonic()-start,child_peak_kib_linux=resource.getrusage(resource.RUSAGE_CHILDREN).ru_maxrss)

def page(file,lang,x,y,width,height):
    from PIL import Image
    if lang not in ('rus','eng','rus+eng'):raise ValueError('Язык rus или eng')
    x,y,width,height=map(int,(x,y,width,height))
    with Image.open(file) as img:
        if img.width*img.height>24000000 or min(x,y)<0 or min(width,height)<1 or x+width>img.width or y+height>img.height:
            raise ValueError("Неверная область")
        with tempfile.TemporaryDirectory() as d:
            path=Path(d)/'crop.png'
            img.crop((x,y,x+width,y+height)).convert('L').save(path)
            return sp.check_output(['tesseract',str(path),'stdout','-l',lang,'--psm','6'],timeout=90,text=True).strip()
if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    sub=p.add_subparsers(required=True)
    for op,f,args in [('climb',altitude,'gpx'),('jadx',source_stats,'directory'),('dictate',vosk_dictate,'wav model'),('captions',whisper,'wav model output'),('ocr',page,'image language x y width height')]:
        cmd=sub.add_parser(op);cmd.set_defaults(action=f)
        for key in args.split():cmd.add_argument(key)
    opts=vars(p.parse_args());action=opts.pop('action')
    print(action(*opts.values()))
