#!/usr/bin/env python3
"""Personal ADB lab for Atlas One. Binds to the PC's IPv4 loopback only."""
import argparse
import features
import concurrent.futures as futures
import contextlib
import http.server
import json
import os
from pathlib import Path
import secrets
import shutil
import sys
import tempfile
import threading
import time
import urllib.parse
from collections import deque
from devices import Android, Problem, PORT, Image, plan, digest, apk_check, number, need

HERE = Path(__file__).resolve().parent
STATIC = HERE/"center"
if not STATIC.is_dir():
    STATIC=HERE.parent/"app/src/main/assets/center"
ROOT = "http://127.0.0.1:"+str(PORT)
FILES = {"/":("index.html","text/html; charset=utf-8"),"/panel.css":("panel.css","text/css"),
         "/panel.js":("panel.js","application/javascript")}
LABELS = {"backup":"Резервная копия","install":"Установка APK","push":"Передача","copy":"Копирование","shot":"Снимок",
          "record":"Запись экрана","scenario":"Сценарий","save":"Сохранение на ПК"}

def safe_message(e):
    return str(e)[:190] if isinstance(e,Problem) else "Не удалось выполнить операцию. Проверьте соединение и место на диске."

class Center:
    def __init__(self, adb, folder):
        self.adb=adb
        self.folder=Path(folder).resolve()
        self.folder.mkdir(mode=0o700,parents=True,exist_ok=True)
        self.desktop=secrets.token_urlsafe(20)
        self.lock=threading.RLock()
        self.devices={}
        self.allowed=set()
        self.sessions={}
        self.pair=None
        self.failures=deque()
        self.events=deque(maxlen=350)
        self.seen=set()
        self.jobs={}
        self.busy=set()
        self.pool=futures.ThreadPoolExecutor(max_workers=4)
        self.cache={}
        self.series={}
        self.clip=None
        self.planned={}
        self.retry={}
        self.halt=threading.Event()
        self.prefs=self.folder/"devices.json"
        try:self.profiles=json.loads(self.prefs.read_text('utf8'))
        except (OSError,ValueError):self.profiles={}
        self.runner=threading.Thread(target=self.tick,daemon=True)
        self.runner.start()

    def profile_id(self,d):
        import hashlib
        return hashlib.sha256(d['serial'].encode()).hexdigest()

    def tick(self):
        while not self.halt.wait(2):
            with self.lock:
                due=[self.planned.pop(k) for k,x in list(self.planned.items()) if x['at']<=time.time()]
                retry=[h for h,t in self.retry.items() if t<=time.monotonic()]
                for h in retry:self.retry[h]=time.monotonic()+30
            for group in due:
                try:
                    self.refresh()
                    self.submit(group['config'])
                except Exception as e:self.log("Запланированный сценарий · "+safe_message(e),"error")
            for host in retry:
                try:
                    if not any(d['serial']==host and d['state']=='device' for d in self.adb.devices().values()):
                        self.adb.connect(host)
                        self.log('Wi-Fi восстановлен. Проверьте устройство и разрешите доступ.')
                except Problem:pass

    def profile(self,key,data):
        d=self.enabled(key)
        group=data.get('group','')
        need(isinstance(group,str) and len(group.strip())<=42,'До 42 символов в названии группы')
        with self.lock:
            self.profiles[self.profile_id(d)]={'group':group.strip(),'star':data.get('star') is True}
            f=self.prefs.with_suffix('.tmp')
            f.write_text(json.dumps(self.profiles,ensure_ascii=False),encoding='utf8')
            f.replace(self.prefs)
        return {}

    def log(self,title,status="ok",device=None):
        with self.lock:
            self.events.appendleft(dict(time=time.strftime("%H:%M:%S"),title=title,
                status=status,device=device["model"] if device else "Центр"))

    def refresh(self):
        found=self.adb.devices()
        with self.lock:
            online={k for k,d in found.items() if d["state"]=="device"}
            for key in self.allowed-online:
                self.adb.frames.pop(key,None)
                self.cache.pop(key,None)
                self.series.pop(key,None)
                for job in self.jobs.values():
                    if job["key"]==key:job["stop"].set()
                self.log("Устройство отключено","warning",self.devices.get(key))
            self.allowed.intersection_update(online)
            self.devices=found
            if self.pair and self.pair["id"] not in online:
                self.pair=None
                self.sessions.clear()
                self.clip=None

    def enabled(self,key):
        with self.lock:
            need(key in self.allowed and key in self.devices,"Нет разрешения на это устройство. Выберите его на компьютере.")
            return self.devices[key]

    def admin(self,token):
        if token and secrets.compare_digest(token,self.desktop):
            return True
        with self.lock:
            seen=self.sessions.get(token,0)
            need(seen and time.monotonic()-seen<1800 and self.pair,"Войдите в Центр устройств заново")
            self.sessions[token]=time.monotonic()
        return False

    def login(self,code):
        need(isinstance(code,str) and code.isascii(), "Проверьте код подключения")
        with self.lock:
            now=time.monotonic()
            while self.failures and self.failures[0]<now-60:self.failures.popleft()
            need(len(self.failures)<6,"Подождите минуту перед новой попыткой")
            if secrets.compare_digest(code,self.desktop):
                return {"token":code,"admin":True}
            if self.pair and self.pair["pin"] and self.pair["end"]>now and secrets.compare_digest(self.pair["pin"],code):
                self.pair["pin"]=None
                token=secrets.token_urlsafe(32)
                self.sessions[token]=now
                self.log("Подключена мобильная панель")
                return {"token":token,"admin":False}
            self.failures.append(now)
            raise Problem("Проверьте код. Для телефона создайте новый код на компьютере.")

    def unpair(self):
        with self.lock:
            p=self.pair
            self.pair=None
            self.sessions.clear()
            self.clip=None
        if p:
            self.log("Доступ с телефона отозван")
            self.adb.reverse(p["dev"],False)

    def pair_phone(self,key):
        self.unpair()
        d=self.enabled(key)
        self.adb.reverse(d,True)
        pin=f"{secrets.randbelow(10**8):08d}"
        with self.lock:
            self.pair={"id":key,"pin":pin,"end":time.monotonic()+180,"dev":d}
        return {"pin":pin,"matrix":features.pin_matrix(pin)}

    def approve(self,key,on):
        with self.lock:
            d=self.devices.get(key)
            need(d and d["state"]=="device","Проверьте подключение Android")
            if on:self.allowed.add(key)
            else:
                self.allowed.discard(key)
                self.adb.frames.pop(key,None)
                self.cache.pop(key,None)
                self.series.pop(key,None)
                for job in self.jobs.values():
                    if job["key"]==key:job["stop"].set()
            revoke=not on and self.pair and self.pair["id"]==key
            self.log("Управление разрешено" if on else "Управление отключено","ok",d)
        if revoke:self.unpair()
        return {}

    def state(self,admin):
        self.refresh()
        with self.lock:
            items=[]
            for k,d in self.devices.items():
                if not admin and k not in self.allowed:continue
                items.append({"id":k,"model":d["model"],"via":d["via"],"state":d["state"],
                    "serial":d["serial"] if admin else "","enabled":k in self.allowed,
                    "control":bool(self.pair and k==self.pair["id"]),
                    "busy":k in self.busy,"stats":self.cache.get(k),"profile":self.profiles.get(self.profile_id(d),{}),
                    "history":list(self.series.get(k,[]))})
            jobs=[{k:v for k,v in j.items() if k not in ("stop",)} for j in self.jobs.values()]
            return {"items":items,"admin":admin,"scheduled":[dict(id=k,at=v["at"],count=len(v["config"]["ids"])) for k,v in self.planned.items()] if admin else [],"retry":bool(self.retry) if admin else False,"paired":bool(self.pair),"jobs":jobs[-90:],
                    "events":list(self.events)[:120],"folder":str(self.folder) if admin else "На компьютере",
                    "optimized":Image is not None}

    def inspect(self,key):
        d=self.enabled(key)
        stats=self.adb.metrics(d)
        try:rows=self.adb.events(d)
        except Problem:
            rows=[];stats["logMissing"]=True
        self.add_events(key,d,rows)
        with self.lock:
            self.enabled(key)
            self.cache[key]=stats
            self.series.setdefault(key,deque(maxlen=60)).append(stats)
        return stats

    def add_events(self,key,d,rows):
        with self.lock:
            self.enabled(key)
            for row in rows:
                event=(key,row["time"],row["app"],row["kind"])
                if event not in self.seen:
                    if len(self.seen)>3000:self.seen.clear()
                    self.seen.add(event)
                    self.log(row["time"]+" · "+row["kind"]+" · "+row["app"],"error",d)

    def submit(self,data,path=None):
        op=data["op"]
        need(op in LABELS,"Неверная операция")
        ids=data.get("ids")
        need(isinstance(ids,list) and 1<=len(ids)<=25 and all(isinstance(k,str) for k in ids)
             and len(set(ids))==len(ids),"Выберите от 1 до 25 разных устройств")
        devices=[self.enabled(k) for k in ids]
        if op in ("push","install"):need(path and path.is_file(),"Выберите файл")
        if op=="install":apk_check(path)
        if op=="record":number(data.get("seconds"),3,180)
        if op=="scenario":plan(data);features.condition(data)
        if op=="backup":need(len(ids)==1,"Укажите один источник")
        if op in ("copy","save"):
            self.enabled(data.get("source"))
            if op=="copy":need(data["source"] not in ids,"Исключите источник из получателей")
            else:need(ids==[data["source"]],"Укажите один источник")
        with self.lock:
            need(set(ids).isdisjoint(self.busy),"На одном из выбранных устройств уже идёт операция")
            self.busy.update(ids)
            for name in list(self.jobs):
                if len(self.jobs)<65:break
                if self.jobs[name]["status"] in ("ok","error","stopped"):del self.jobs[name]
            entries=[]
            for d in devices:
                job={"id":secrets.token_hex(8),"title":LABELS[op],"model":d["model"],"key":d["id"],
                     "status":"queued","detail":"В очереди","stop":threading.Event()}
                self.jobs[job["id"]]=job
                entries.append((d,job))
            self.log(LABELS[op]+" · выбрано устройств "+str(len(ids)))
        refs=[len(entries)]
        def work(d,j):
            status="ok"
            try:
                self.enabled(d["id"])
                need(not j["stop"].is_set(),"Остановлено")
                j.update(status="active",detail="Выполняется")
                result=self.execute(d,j,data,path)
            except Exception as e:
                status="stopped" if j["stop"].is_set() else "error"
                result=safe_message(e)
            finally:
                with self.lock:
                    self.busy.discard(d["id"])
                    refs[0]-=1
                    if path and not refs[0]:
                        with contextlib.suppress(OSError):path.unlink()
            with self.lock:
                j.update(status=status,detail=result)
                self.log(j["title"]+" · "+result,status,d)
                if op=="scenario":
                    try:
                        hist=self.folder/"history.jsonl"
                        if hist.exists() and hist.stat().st_size>2**20:hist.replace(self.folder/"history.previous.jsonl")
                        with hist.open('a',encoding='utf8') as f:
                            f.write(json.dumps(dict(time=int(time.time()),device=d["model"],status=status,steps=data["steps"],summary=result),ensure_ascii=False)+'\n')
                    except OSError:self.log("Не удалось записать историю","error")
        for d,j in entries:self.pool.submit(work,d,j)
        return {"accepted":len(ids)}

    def execute(self,d,job,data,path):
        op=data["op"]
        if op=="push":return self.adb.push(d,path,data["name"],data["digest"])
        if op=="install":return self.adb.install(d,path)
        if op=="shot":return self.adb.shot(d,self.folder)
        if op=="record":return self.adb.record(d,self.folder,data["seconds"],data)
        if op=="backup":return features.backup(self.adb,d,self.folder,data.get("names"),job["stop"])
        if op in ("save","copy"):
            src=self.enabled(data["source"])
            name=data["name"]
            with tempfile.TemporaryDirectory(dir=self.folder) as td:
                item=Path(td)/"incoming"
                self.adb.pull(src,name,item)
                if op=="save":
                    dest=self.folder/(secrets.token_hex(4)+"-"+name)
                    item.rename(dest)
                    return dest.name
                self.enabled(d["id"])
                return self.adb.push(d,item,name,digest(item))
        steps,pkg,runner,delay=plan(data)
        rule=features.condition(data)
        if rule['metric'] and not features.matches(rule,self.inspect(d['id'])):
            return 'Пропуск · условие не выполнилось'
        summary=[]
        for n,step in enumerate(steps,1):
            self.enabled(d["id"])
            need(not job["stop"].is_set(),"Остановлено")
            job["detail"]=f"Шаг {n} из {len(steps)} · {step}"
            try:
                if step=="events":
                    rows=self.adb.events(d)
                    self.add_events(d["id"],d,rows)
                    msg="Событий в журнале Android · "+str(len(rows))
                else:
                    msg=self.adb.run_step(d,step,pkg,runner,delay,self.folder,job["stop"])
            except Problem as ex:raise Problem(job["detail"]+" · "+str(ex))
            summary.append(msg)
            self.log(job["detail"]+" · "+msg,"ok",d)
        return " / ".join(summary)

    def action(self,token,data):
        admin=self.admin(token)
        op=data.get("op")
        key=data.get("id","")
        if op=="state":
            result=self.state(admin)
            self.admin(token)
            return result
        if op=="profile":
            need(admin,'Профили изменяются на ПК')
            return self.profile(key,data)
        if op=="clipboard":
            with self.lock:
                if 'text' in data:
                    v=data['text']
                    need(isinstance(v,str) and len(v)<=4000,'До 4000 символов')
                    self.clip=(v,time.monotonic()+90)
                    return {}
                v,self.clip=self.clip,None
                need(v and v[1]>time.monotonic(),'Буфер пуст или истекли 90 секунд')
                return {"text":v[0]}
        if op=="cancelRetry":
            need(admin,'Только на ПК')
            with self.lock:self.retry.clear()
            return {}
        if op in ('schedule','unschedule'):
            need(admin,'Расписание доступно на ПК')
            with self.lock:
                if op=='unschedule':
                    self.planned.pop(key,None)
                    return {}
                when=data.get('at',0)
                need(type(when) is int and time.time()<when<=time.time()+31*86400,'Выберите будущее время в пределах 31 дня')
                plan(data);features.condition(data)
                ids=data.get("ids")
                need(isinstance(ids,list) and 1<=len(ids)<=25 and len(set(ids))==len(ids),'Проверьте список устройств')
                for k in ids:self.enabled(k)
                need(len(self.planned)<50,'В расписании уже 50 заданий')
                self.planned[secrets.token_hex(6)]={'at':when,'config':dict(data,op='scenario')}
                self.log("Сценарий добавлен в расписание")
                return {}
        if op=="export":
            dest=self.folder/("atlas-"+time.strftime("%Y%m%d-%H%M%S")+"-"+secrets.token_hex(3)+".json")
            with self.lock:
                report={"events":list(self.events),"jobs":[{k:v for k,v in j.items() if k!="stop"} for j in self.jobs.values()],"metrics":dict(self.cache)}
            with dest.open("x",encoding="utf-8") as out:json.dump(report,out,ensure_ascii=False,indent=2)
            return {"name":dest.name}
        if op in ("remember","restore"):
            file=self.folder/"scenario.json"
            with self.lock:
                if op=="restore":
                    need(file.is_file(),"Сначала сохраните свой сценарий")
                    data=json.loads(file.read_text("utf-8"))
                steps,pkg,runner,delay=plan(data)
                config={"steps":steps,"package":pkg,"runner":runner,"delay":delay,**features.condition(data)}
                if op=="remember":
                    with tempfile.NamedTemporaryFile(mode="w",dir=self.folder,delete=False,encoding="utf-8") as out:
                        json.dump(config,out,ensure_ascii=False,indent=2)
                    Path(out.name).replace(file)
                return config
        if op=="logout":
            if not admin:
                with self.lock:self.sessions.pop(token,None)
            return {}
        if op in ("allow","connect","pair","unpair","scrcpy"):
            need(admin,"Действие доступно только с компьютера")
            if op=="allow":return self.approve(key,data.get("enabled") is True)
            if op=="connect":
                host=data.get("host","")
                result=self.adb.connect(host)
                if data.get("reconnect") is True:
                    with self.lock:self.retry[host]=time.monotonic()+30
                return {"message":result}
            if op=="pair":return self.pair_phone(key)
            if op=="unpair":self.unpair();return {}
            d=self.enabled(key)
            app=shutil.which("scrcpy")
            need(app,"Для отдельного окна установите scrcpy на компьютер")
            subprocess.Popen([app,"--serial",d["serial"],*features.stream_args(data)],stdin=subprocess.DEVNULL,
                             stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
            return {}
        if op=="stop":
            with self.lock:
                job=self.jobs.get(key)
                need(job and job["status"] in ("queued","active"),"Операция уже завершилась")
                job["stop"].set()
            return {}
        if op=="metrics":return self.inspect(key)
        if op=="files":return {"files":self.adb.files(self.enabled(key))}
        if op=="frame":
            frame=self.adb.frame(self.enabled(key),data.get("wide") is True)
            self.admin(token)
            self.enabled(key)
            return frame
        if op=="input":
            need(not self.pair or self.pair["id"]!=key or admin,"Управляйте этим телефоном с компьютера")
            self.adb.control(self.enabled(key),data);return {}
        if op in ("push","install"):raise Problem("Выберите файл")
        return self.submit(data)

    def close(self):
        self.halt.set()
        self.runner.join(3)
        with self.lock:
            for j in self.jobs.values():j["stop"].set()
        with contextlib.suppress(Problem):self.unpair()
        self.pool.shutdown(wait=True)

class Handler(http.server.BaseHTTPRequestHandler):
    def log_message(self,*args):
        pass

    def reply(self,code,result,mime=None):
        if not mime:
            if isinstance(result,bytes):
                mime="image/png" if result.startswith(b"\x89PNG") else "image/jpeg"
            else:
                result=json.dumps(result,ensure_ascii=False).encode()
                mime="application/json; charset=utf-8"
        self.send_response(code)
        self.send_header("Content-Type",mime)
        self.send_header("Content-Length",str(len(result)))
        self.send_header("Cache-Control","no-store")
        self.send_header("X-Content-Type-Options","nosniff")
        self.send_header("X-Frame-Options","DENY")
        self.send_header("Referrer-Policy","no-referrer")
        self.send_header("Content-Security-Policy","default-src 'none'; connect-src 'self'; script-src 'self'; style-src 'self'; img-src blob:; frame-ancestors 'none'; base-uri 'none'")
        self.end_headers()
        self.wfile.write(result)

    def trusted(self):
        return self.headers.get("Host")==ROOT[7:] and self.headers.get("Origin",ROOT)==ROOT

    def do_GET(self):
        if not self.trusted() or self.path not in FILES:
            self.reply(404,{});return
        path,mime=FILES[self.path]
        self.reply(200,(STATIC/path).read_bytes(),mime)

    def upload(self,center,op,size,token):
        need(op in ("push","install") and size>0,"Выберите непустой файл")
        need(size+32*1024**2 < shutil.disk_usage(center.folder).free,"Недостаточно места на ПК")
        ids=self.headers.get("X-Targets","").split(",")
        need(1<=len(ids)<=25 and len(set(ids))==len(ids),"Выберите до 25 разных устройств")
        for k in ids:center.enabled(k)
        name=urllib.parse.unquote(self.headers.get("X-Name","file"))
        need(op!="install" or name.lower().endswith(".apk"),"Выберите APK")
        with tempfile.NamedTemporaryFile(dir=center.folder,delete=False,suffix=".apk" if op=="install" else ".tmp") as f:
            tmp=Path(f.name)
            try:
                while size:
                    chunk=self.rfile.read(min(size,1024**2))
                    need(chunk,"Файл передан не полностью")
                    f.write(chunk);size-=len(chunk)
                f.close()
                center.admin(token)
                result=center.submit({"op":op,"ids":ids,"name":name,"digest":digest(tmp)},tmp)
            except Exception:
                f.close();tmp.unlink(missing_ok=True);raise
        return result

    def do_POST(self):
        if not self.trusted() or self.path!="/api" or self.headers.get("X-Atlas")!="1":
            self.reply(403,{});return
        try:
            self.connection.settimeout(60)
            size=int(self.headers.get("Content-Length","0"))
            center=self.server.center
            token=self.headers.get("X-Session","")
            if "X-Upload" in self.headers:
                center.admin(token)
                result=self.upload(center,self.headers["X-Upload"],size,token)
            else:
                need(0<size<32768,"Проверьте параметры")
                data=json.loads(self.rfile.read(size))
                need(isinstance(data,dict),"Ожидается запрос")
                if data.get("op")=="login":result=center.login(data["code"])
                else:result=center.action(token,data)
            self.reply(200,result)
        except (BrokenPipeError,ConnectionResetError):
            pass
        except Exception as e:
            self.reply(400,{"error":safe_message(e)})

class LocalServer(http.server.ThreadingHTTPServer):
    request_queue_size=32
    def __init__(self,center):
        super().__init__(("127.0.0.1",PORT),Handler)
        self.center=center

def main():
    parser=argparse.ArgumentParser(description="Атлас One · Центр устройств")
    parser.add_argument("--adb",default="adb",help="Путь к adb в Android Platform Tools")
    parser.add_argument("--out",type=Path,default=Path.home()/"Atlas-Center")
    parser.add_argument("--record-scrcpy",action="store_true",help="Сохранять MP4 на ПК через scrcpy 3+ без звука")
    args=parser.parse_args()
    recorder=None
    if args.record_scrcpy:
        recorder=shutil.which("scrcpy")
        if not recorder:sys.exit("Для записи на ПК добавьте scrcpy 3+ в PATH или запустите без --record-scrcpy.")
        os.environ["ADB"]=args.adb
    if not shutil.which(args.adb):sys.exit("Установите Android Platform Tools и укажите --adb с путём к adb.")
    if not (STATIC/"index.html").is_file():sys.exit("Распакуйте архив панели целиком.")
    center=Center(Android(args.adb,recorder=recorder),args.out)
    with LocalServer(center) as server:
        print("Атлас One  •  Центр устройств\nОткройте",ROOT,"на этом компьютере.")
        print("Ключ компьютера:",center.desktop)
        print("Не передавайте ключ другим. Для телефона создайте отдельный код в панели.")
        print("Файлы:",center.folder,"\nCtrl+C — завершить после активных операций.",flush=True)
        if not Image:print("Для уменьшенных кадров установите Pillow. Сейчас передаются полные PNG.")
        try:server.serve_forever()
        except KeyboardInterrupt:pass
        finally:center.close()

if __name__=="__main__":main()
