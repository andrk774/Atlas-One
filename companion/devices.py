"""Local Android developer tools. Only enumerated, explicitly approved transports."""
import hashlib
import io
import ipaddress
import os
from pathlib import Path
import re
import secrets
import shutil
import struct
import subprocess
import tempfile
import threading
import time
import zipfile

try:
    from PIL import Image
except ImportError:
    Image = None

PORT = 8765
BASE = "/sdcard/Download/Atlas"
APP = r"[a-zA-Z][a-zA-Z0-9_]*(?:\.[a-zA-Z][a-zA-Z0-9_]*)+"
RUNNER = re.compile(APP + r"/[.]?[A-Za-z_][.\w]*", re.ASCII)
KEYS = {"back":"KEYCODE_BACK","home":"KEYCODE_HOME","recent":"KEYCODE_APP_SWITCH"}
STEPS = {"launch","wait","check","stats","events","shot","test","ocr","reference","compare"}
SAFE = re.compile(r"[a-zA-Z0-9][a-zA-Z0-9_.-]{0,119}")

class Problem(Exception):
    pass

def need(ok, msg):
    if not ok:
        raise Problem(msg)

def number(value, low, high):
    need(type(value) is int and low <= value <= high, "Число вне диапазона")
    return value

def digest(path):
    h = hashlib.sha256()
    with path.open("rb") as f:
        for buf in iter(lambda:f.read(1024*1024), b""):
            h.update(buf)
    return h.hexdigest()

def filename(value):
    name = re.sub(r"[^A-Za-z0-9_.-]+", "_", str(value).replace("\\","/").split("/")[-1])
    stem, ext = os.path.splitext(name.strip("._-"))
    return secrets.token_hex(5)+"-"+(stem[:80] or "file")+ext[:15]

def plan(data):
    steps = data.get("steps")
    need(isinstance(steps,list) and 1 <= len(steps) <= 20 and
         all(isinstance(s,str) and s in STEPS for s in steps),"Выберите от 1 до 20 шагов")
    package=data.get("package","")
    if "launch" in steps or "check" in steps:
        need(isinstance(package,str) and len(package)<=190 and re.fullmatch(APP,package),"Проверьте имя пакета")
    runner=data.get("runner","")
    if "test" in steps:
        need(isinstance(runner,str) and len(runner)<=240 and RUNNER.fullmatch(runner),"Укажите компонент установленного теста")
    return steps,package,runner,number(data.get("delay",3),1,60)

def apk_check(path):
    try:
        with zipfile.ZipFile(path) as z:
            need(z.namelist().count("AndroidManifest.xml")==1,"Выберите одиночный APK с AndroidManifest.xml")
    except (zipfile.BadZipFile,OSError):
        raise Problem("Не удалось прочитать APK")

def command(args, timeout=15, binary=False):
    try:
        p=subprocess.run(args,stdout=subprocess.PIPE,stderr=subprocess.PIPE,timeout=timeout,
                         stdin=subprocess.DEVNULL,check=False)
    except subprocess.TimeoutExpired:
        raise Problem("Время ожидания истекло. Проверьте состояние на устройстве.")
    except OSError:
        raise Problem("Не удалось запустить инструмент. Проверьте Android Platform Tools.")
    if p.returncode:
        error=(p.stderr+p.stdout[:200]).decode("utf-8","replace").strip()
        msg=re.search(r"(INSTALL_[A-Z_]+)",error)
        if msg:raise Problem(msg[1]+" · Android отклонил APK, текущая установка сохранена")
        if "offline" in error or "not found" in error:raise Problem("Устройство отключено")
        if "unauthorized" in error:raise Problem("Подтвердите отладку на устройстве")
        raise Problem(error[:180] or "Команда ADB отклонена")
    return p.stdout if binary else p.stdout.decode("utf-8","replace").strip()

def parse_devices(text):
    result={}
    for line in text.splitlines():
        parts=line.split()
        if len(parts)<2 or parts[1] not in ("device","offline","unauthorized","recovery","bootloader"):
            continue
        fields=dict(x.split(":",1) for x in parts[2:] if ":" in x)
        tid=fields.get("transport_id","")
        serial=parts[0]
        key=hashlib.sha256((serial+"#"+tid).encode()).hexdigest()[:16]
        state=parts[1]
        if state=="device" and not tid.isdecimal():state="old"
        result[key]=dict(id=key,serial=serial,tid=tid,model=fields.get("model",serial).replace("_"," "),
                         state=state,via="Эмулятор" if serial.startswith("emulator-") else
                         "Wi-Fi" if ":" in serial or "_adb-tls-connect" in serial else "USB")
    return result

def parse_stats(raw):
    def num(rx,scale=1):
        m=re.search(rx,raw,re.M|re.I)
        return round(float(m[1])/scale,1) if m else None
    total=num(r"^MemTotal:\s+(\d+)",1024)
    avail=num(r"^MemAvailable:\s+(\d+)",1024)
    return {"total":total, "used":round(total-avail,1) if total and avail is not None else None,
            "battery":num(r"^\s*level:\s*(\d+)"),"temp":num(r"^\s*temperature:\s*(-?\d+)",10),
            "cpu":num(r"^\s*([\d.]+)%\s+TOTAL\b")}

def parse_events(raw):
    rows=[]
    for line in raw.splitlines():
        m=re.search(r"^(\d\d-\d\d [\d:.]+).*?\b(am_anr|am_crash)\s*:\s*\[[^,]*,\d+,([a-zA-Z0-9_.:-]+),",line)
        if m:
            rows.append({"time":m[1],"kind":"ANR" if m[2]=="am_anr" else "Сбой","app":m[3]})
    return rows[-60:]

class Android:
    def __init__(self,adb="adb",run=command,recorder=None):
        self.recorder=recorder
        self.adb=adb
        self.run=run
        self.frames={}
        self.locks={}
        self.recording=set()
        self.lock=threading.Lock()

    def devices(self):
        return parse_devices(self.run([self.adb,"devices","-l"]))

    def connect(self,host):
        try:
            ip,port=host.split(":")
            addr=ipaddress.IPv4Address(ip)
            need(any(addr in ipaddress.ip_network(n) for n in ("10.0.0.0/8","192.168.0.0/16","172.16.0.0/12"))
                 and port.isdecimal() and 1<=int(port)<=65535,"Нужен локальный IPv4 и порт")
        except (ValueError,AttributeError):
            raise Problem("Используйте IPv4:порт из раздела беспроводной отладки")
        answer=self.run([self.adb,"connect",host],timeout=12)
        need(answer.startswith(("connected to ","already connected to ")),"Нет подключения. Сначала выполните сопряжение в Android.")
        return "Подключено"

    def call(self,d,*args,**kw):
        need(d["state"]=="device" and d["tid"].isdecimal(),"Устройство не готово")
        return self.run([self.adb,"-t",d["tid"],*args],**kw)

    def reverse(self,d,enable):
        port="tcp:"+str(PORT)
        if enable:
            self.call(d,"reverse","--no-rebind",port,port)
        else:
            current=self.call(d,"reverse","--list")
            if any(line.split()[-2:]==[port,port] for line in current.splitlines()):
                self.call(d,"reverse","--remove",port)

    def metrics(self,d):
        # Only the aggregate CPU line, memory counters and battery fields leave the phone.
        return parse_stats(self.call(d,"shell","dumpsys battery; cat /proc/meminfo; dumpsys cpuinfo | grep TOTAL || true",timeout=20))

    def events(self,d):
        return parse_events(self.call(d,"logcat","-b","events","-d","-v","threadtime","-s","am_anr","am_crash",timeout=30))

    def capture(self,d):
        data=self.call(d,"exec-out","screencap","-p",timeout=30,binary=True)
        need(data.startswith(b"\x89PNG\r\n\x1a\n") and len(data)>32 and b"IEND" in data[-20:],"Не удалось получить кадр")
        return data

    def frame(self,d,wide):
        key=d["id"]
        with self.lock:
            guard=self.locks.setdefault(key,threading.Lock())
            ttl=2.5 if key in self.recording else 0.6
        with guard:
            prev=self.frames.get(key)
            if prev and time.monotonic()-prev[0]<ttl and prev[1]==wide:
                return prev[2]
            data=self.capture(d)
            width,height=struct.unpack(">II",data[16:24])
            need(0<width*height<=40000000,"Неподдерживаемый размер кадра")
            if Image:
                with Image.open(io.BytesIO(data)) as im:
                    im.thumbnail((960,1580) if wide else (320,540))
                    buf=io.BytesIO()
                    im.convert("RGB").save(buf,format="JPEG",quality=78)
                    data=buf.getvalue()
            self.frames[key]=(time.monotonic(),wide,data,width,height)
            return data

    def control(self,d,data):
        key=data.get("key","")
        if key in KEYS:
            self.call(d,"shell","input","keyevent",KEYS[key]);return
        need(key in ("tap","swipe"),"Неизвестное действие")
        frame=self.frames.get(d["id"])
        need(frame and time.monotonic()-frame[0]<15,"Обновите изображение перед управлением")
        points=data.get("points")
        need(isinstance(points,list) and len(points)==(2 if key=="tap" else 4),"Неверные координаты")
        args=[str(round(number(n,0,10000)*(frame[3+i%2]-1)/10000)) for i,n in enumerate(points)]
        if key=="swipe":args.append(str(number(data.get("ms",350),80,1500)))
        self.call(d,"shell","input",key,*args)

    def files(self,d):
        raw=self.call(d,"shell","if [ -d /sdcard/Download/Atlas ]; then ls -1 /sdcard/Download/Atlas; fi")
        return [v for v in raw.splitlines() if SAFE.fullmatch(v)]

    def pull(self,d,name,dest):
        need(isinstance(name,str) and SAFE.fullmatch(name) and name in self.files(d),"Выберите файл из Download/Atlas")
        remote=BASE+"/"+name
        # Some Android 9 builds ship a readlink without a working -f.
        # 'name' is a single, previously enumerated ASCII component.
        self.call(d,"shell",f"test -f {remote} && test ! -L {remote} && test ! -L {BASE} && test ! -L /sdcard/Download")
        self.call(d,"pull",remote,str(dest),timeout=900)
        need(dest.is_file() and self.call(d,"shell","sha256sum",remote,timeout=240).split()[0]==digest(dest),"Файл изменился при копировании")

    def push(self,d,path,name,sha):
        self.call(d,"shell",f"mkdir -p {BASE} && test ! -L {BASE} && test ! -L /sdcard/Download")
        target=BASE+"/"+filename(name)
        self.call(d,"push",str(path),target,timeout=900)
        need(self.call(d,"shell","sha256sum",target,timeout=240).split()[0]==sha,"Хеши файлов не совпали")
        return target

    def install(self,d,path):
        flags=["--no-streaming"] if d["via"]=="Эмулятор" else []
        result=self.call(d,"install",*flags,"-r",str(path),timeout=900)
        need("Success" in result,"Android не подтвердил установку")
        return "APK установлен"

    def output(self,d,folder,ext):
        return folder/(time.strftime("%Y%m%d-%H%M%S")+"-"+d["id"][:6]+"-"+secrets.token_hex(3)+ext)

    def shot(self,d,folder):
        dest=self.output(d,folder,".png")
        dest.write_bytes(self.capture(d))
        return dest.name

    def record(self,d,folder,seconds,options=None):
        from features import settings, resolution, verify_video, stream_args
        _,edge,rate=settings(options or {})
        number(seconds,3,180)
        with self.lock:
            need(d["id"] not in self.recording,"Запись уже идёт")
            self.recording.add(d["id"])
        dest=self.output(d,folder,".mp4")
        remote="/sdcard/Download/Atlas/"+dest.name
        try:
            if self.recorder:
                need(d["state"]=="device" and d["tid"].isdecimal(),"Устройство не готово")
                opts=stream_args(dict(options or {},sound=False))
                # One capture only. Never retry or switch recorder after a partial capture.
                self.run([self.recorder,"--serial",d["serial"],"--no-playback","--no-control",
                          "--time-limit="+str(seconds),"--record="+str(dest),*opts],timeout=seconds+30)
                need(dest.is_file(),"scrcpy не создал файл MP4")
                return verify_video(dest,seconds)
            self.call(d,"shell",f"mkdir -p {BASE} && test ! -L {BASE} && test ! -L /sdcard/Download")
            shape=resolution(self.call(d,"shell","wm","size"),edge)
            # Never extend the requested capture window.
            span=seconds
            self.call(d,"shell","screenrecord",*shape,"--bit-rate",str(rate*1000000),"--time-limit",str(span),remote,timeout=span+40)
            self.call(d,"pull",remote,str(dest),timeout=600)
            return verify_video(dest,seconds)
        finally:
            with self.lock:self.recording.discard(d["id"])

    def run_step(self,d,step,package,runner,delay,folder,stopped):
        if step in ("ocr","reference","compare"):
            from features import image_step
            return image_step(self,d,step,folder)
        if step=="wait":
            need(not stopped.wait(delay),"Остановлено")
            return "Пауза "+str(delay)+" с"
        if step=="stats":
            s=self.metrics(d)
            need(any(v is not None for v in s.values()),"Метрики недоступны")
            return " · ".join(k+" "+str(v) for k,v in s.items() if v is not None)
        if step=="events":
            return "Записей о сбоях и ANR в буфере: "+str(len(self.events(d)))
        if step=="shot":
            return self.shot(d,folder)
        if step=="test":
            suites=self.call(d,"shell","pm","list","instrumentation")
            need("instrumentation:"+runner+" " in suites,"Этот тестовый пакет не установлен")
            result=self.call(d,"shell","am","instrument","-w",runner,timeout=600)
            match=re.search(r"OK \(([1-9]\d*) tests?\)",result)
            need(match and "FAILURES" not in result and "INSTRUMENTATION_FAILED" not in result,"Тест завершился с ошибкой или без подтверждения результата")
            return "Пройдено тестов: "+match[1]
        if step=="launch":
            apps=self.call(d,"shell","pm","list","packages","-3",package)
            need("package:"+package in apps.splitlines(),"Пользовательское приложение не найдено")
            # On Android 9 the launcher need not declare CATEGORY_DEFAULT.
            # Resolve an explicit home-screen component before starting it.
            intent=("-a","android.intent.action.MAIN","-c","android.intent.category.LAUNCHER")
            resolved=self.call(d,"shell","cmd","package","resolve-activity","--brief",*intent,"-p",package)
            components=[v for v in resolved.splitlines() if v.startswith(package+"/") and RUNNER.fullmatch(v)]
            need(len(components)==1,"Не найдено окно запуска "+package)
            out=self.call(d,"shell","am","start","-W",*intent,"-n",components[0],timeout=60)
            need("Status: ok" in out,"Нет подтверждения запуска "+package)
            elapsed=re.search(r"TotalTime:\s*(\d+)",out)
            return package+(" · "+elapsed[1]+" мс" if elapsed else " · открыто")
        if step=="check":
            raw=self.call(d,"shell","dumpsys activity activities")
            shown=any(re.search(r"(?:mResumedActivity|topResumedActivity|ResumedActivity|mFocusedActivity)",line)
                      and re.search(r"\b"+re.escape(package)+r"/",line) for line in raw.splitlines())
            need(shown,"Не удалось подтвердить активное окно "+package)
            return "На экране "+package
        raise Problem("Неизвестный шаг")
