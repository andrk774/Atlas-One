"""Local video checks, diagnostic history and optional image processing."""
from pathlib import Path
import collections, io, json, math, os, secrets, shutil, struct, subprocess, tempfile, time, zipfile
from devices import Problem, need, number, Image, digest

def boxes(f,start,end):
    at=start
    while end-at>=8:
        f.seek(at)
        size,kind=struct.unpack('>I4s',f.read(8))
        header=8
        if size==1:
            size=struct.unpack('>Q',f.read(8))[0]
            header=16
        if size==0:size=end-at
        need(header<=size<=end-at,'Неполный блок MP4')
        yield kind,at+header,at+size
        at+=size

def video_info(path):
    """Read the video track duration and sample count without loading the mdat."""
    with path.open('rb') as f:
        def children(beg,end):return {k:(a,b) for k,a,b in boxes(f,beg,end)}
        def read(box,off,count):
            need(off+count<=box[1]-box[0],"Оборван заголовок MP4")
            f.seek(box[0]+off)
            return f.read(count)
        try:
            root=children(0,path.stat().st_size)
            need(b'mdat' in root and root[b'mdat'][1]>root[b'mdat'][0],'Нет данных записи')
            for kind,a,b in boxes(f,*root[b'moov']):
                if kind!=b'trak':continue
                md=children(*children(a,b)[b'mdia'])
                if read(md[b'hdlr'],8,4)!=b'vide':continue
                h=md[b'mdhd']
                long=read(h,0,1)==b'\x01'
                scale,ticks=struct.unpack('>IQ' if long else '>II',read(h,20 if long else 12,12 if long else 8))
                st=children(*children(*md[b'minf'])[b'stbl'])
                frames=struct.unpack('>I',read(st[b'stsz'],8,4))[0]
                need(frames>0 and ticks>0 and scale>0,"В видео нет кадров")
                return ticks/scale,frames
        except (KeyError,struct.error):pass
    raise Problem("В MP4 нет завершённой видеодорожки")

def verify_video(path,requested):
    duration,frames=video_info(path)
    desc=f"{path.name} · {duration:.2f} из {requested} с · {frames} кадров"
    if duration<requested-.1 or frames<2:
        raise Problem("Неполная запись сохранена · "+desc)
    if frames<duration*2:
        raise Problem("Редкие кадры · запись сохранена · "+desc)
    return desc

def resolution(raw,long_edge):
    import re
    pairs=re.findall(r'(\d+)x(\d+)',raw)
    if not pairs:return []
    w,h=map(int,pairs[-1])
    if max(w,h)<=long_edge:return []
    return ['--size','x'.join(str(max(16,int(n*long_edge/max(w,h)/16)*16)) for n in (w,h))]

def settings(data):
    fps=number(data.get('fps',30),5,60)
    size=number(data.get('size',1280),480,2160)
    rate=number(data.get('rate',4),1,20)
    return fps,size,rate

def stream_args(data):
    fps,size,rate=settings(data)
    return ['--max-size',str(size),'--max-fps',str(fps),'--video-bit-rate',str(rate)+'M']+([] if data.get('sound') is True else ['--no-audio'])

def condition(data):
    metric=data.get('metric','')
    need(metric in ('','battery','cpu','temp','ram'),'Неизвестное условие')
    op=data.get('compare','ge')
    need(op in ('le','ge'),'Выберите вид сравнения')
    return dict(metric=metric,compare=op,limit=number(data.get('limit',80),0,100))

def matches(rule,stats):
    k=rule['metric']
    if not k:return True
    v=stats.get(k)
    if k=='ram' and stats.get('total') and stats.get('used') is not None:v=stats['used']*100/stats['total']
    need(v is not None,'Нет показателя для проверки условия')
    return v>=rule['limit'] if rule['compare']=='ge' else v<=rule['limit']

def image_step(adb,d,step,folder):
    buf=adb.capture(d)
    if step=='ocr':
        exe=shutil.which('tesseract')
        need(exe,'Установите Tesseract OCR с языковыми пакетами rus и eng на ПК')
        langs=subprocess.run([exe,'--list-langs'],capture_output=True,timeout=10).stdout.decode('utf8','replace').splitlines()
        chosen='+'.join(k for k in ['rus','eng'] if k in langs)
        need(chosen,'Нет языковых пакетов rus или eng')
        p=subprocess.run([exe,'stdin','stdout','-l',chosen],input=buf,capture_output=True,timeout=55)
        need(p.returncode==0,'Распознавание не удалось')
        text=p.stdout.decode('utf8','replace').strip()
        need(text,'Текст не найден')
        out=adb.output(d,folder,'.txt')
        out.write_text(text,encoding='utf8')
        return 'Текст на ПК · '+out.name
    need(Image,'Для сравнения установите Pillow на ПК')
    from PIL import ImageChops
    ref=folder/('reference-'+d['id']+'.png')
    if step=='reference':
        ref.write_bytes(buf)
        return 'Эталон · '+ref.name
    need(ref.is_file(),'Сначала сохраните эталон на этом устройстве')
    with Image.open(ref) as old,Image.open(io.BytesIO(buf)) as new:
        need(old.size==new.size,'Размер экрана изменился')
        old.thumbnail((1024,1600));new.thumbnail((1024,1600))
        delta=ImageChops.difference(old.convert('RGB'),new.convert('RGB'))
        channels=delta.split()
        mask=ImageChops.lighter(ImageChops.lighter(channels[0],channels[1]),channels[2])
        percent=100*sum(mask.histogram()[17:])/(mask.width*mask.height)
        target=adb.output(d,folder,'-diff.png')
        delta.save(target)
        return f'Изменилось {percent:.2f}% пикселей · {target.name}'

def backup(adb,d,folder,names,stop):
    files=set(adb.files(d))
    need(isinstance(names,list) and 0<len(names)<=250 and all(isinstance(n,str) and n in files for n in names),'Выберите файлы для копии')
    target=adb.output(d,folder,'-backup.zip')
    with tempfile.TemporaryDirectory(dir=folder) as td:
        tmp=Path(td)/'backup.zip'
        index={}
        with zipfile.ZipFile(tmp,'w',allowZip64=True) as z:
            for name in dict.fromkeys(names):
                need(not stop.is_set(),'Остановлено')
                f=Path(td)/'item'
                adb.pull(d,name,f)
                index[name]=digest(f)
                z.write(f,'files/'+name)
                f.unlink()
            z.writestr('SHA256.json',json.dumps(index,indent=2))
        with zipfile.ZipFile(tmp) as z:need(z.testzip() is None,'Ошибка проверки копии')
        tmp.replace(target)
    return target.name+' · файлов '+str(len(index))

def pin_matrix(pin):
    """QR Code Model 2, version 1-L, numeric, fixed mask 0. Never sent to a web service."""
    need(len(pin)==8 and pin.isascii() and pin.isdigit(),'Неверная длина кода')
    stream='0001'+format(len(pin),'010b')+''.join(format(int(pin[i:i+3]),'0%db'%({3:10,2:7,1:4}[len(pin[i:i+3])])) for i in range(0,8,3))+'0000'
    stream+='0'*(-len(stream)%8)
    words=[int(stream[i:i+8],2) for i in range(0,len(stream),8)]
    words+=([236,17]*10)[:19-len(words)]
    def mul(a,b):
        out=0
        while b:
            if b&1:out^=a
            a=(a<<1)^(0x11d if a&128 else 0)
            b>>=1
        return out
    remainder=[0]*7
    for x in words:
        v=remainder.pop(0)^x
        remainder.append(0)
        for n,g in enumerate([127,122,154,164,11,68,117]):remainder[n]^=mul(v,g)
    bits=iter(''.join(format(x,'08b') for x in words+remainder))
    m=[[None]*21 for _ in range(21)]
    for i in range(21):m[6][i]=m[i][6]=1-i%2
    for x,y in ((3,3),(17,3),(3,17)):
        for i in range(max(0,y-4),min(21,y+5)):
            for j in range(max(0,x-4),min(21,x+5)):
                m[i][j]=int(max(abs(i-y),abs(j-x)) not in (2,4))
    fmt=0x77c4
    for i in range(15):
        b=(fmt>>i)&1
        if i<8:m[i+(i>=6)][8]=m[8][20-i]=b
        else:m[8][7 if i==8 else 14-i]=m[6+i][8]=b
    m[13][8]=1
    for n,x in enumerate([20,18,16,14,12,10,8,5,3,1]):
        for y in (range(21) if n%2 else range(20,-1,-1)):
            for j in (x,x-1):
                if m[y][j] is None:m[y][j]=int(next(bits))^int((j+y)%2==0)
    return m
