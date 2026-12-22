package ru.torrent;

import ru.atlas.one.Limits;

import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** A single foreground service owns the ordered queue. A worker owns one native session. */
public final class Transfer extends Service {
    static final String START="ru.atlas.one.BT_START",STOP="ru.atlas.one.BT_PAUSE",SEED="ru.atlas.one.BT_SEED";
    static final String CH="torrent.transfer";
    static final int NOTIFY=6137;
    static final class Live {
        private static final java.util.concurrent.atomic.AtomicLong serial=new java.util.concurrent.atomic.AtomicLong();
        volatile long order=serial.incrementAndGet();
        final String id,name;
        final boolean fromFeed,needsCopy;
        final long cap;
        volatile String info="В очереди",trackers="Трекеры ещё не опрошены";
        volatile long have,total,rate,up,average;
        volatile int peers,seeds,parts;
        volatile boolean running,manual,hold,seeding,copying,scheduled,verified;
        volatile Engine engine;
        volatile File path;
        Live(Jobs.Item job){
            name=job.name;fromFeed=job.fromFeed;cap=job.cap;needsCopy=job.needsCopy();
            id=job.id;have=job.have;total=job.total;seeding=job.done&&!job.needsCopy();}
        boolean stop(){return manual||hold||Thread.currentThread().isInterrupted();}
    }
    static final ConcurrentMap<String,Live> active=new ConcurrentHashMap<>();
    static boolean owns(String id){return id!=null&&active.containsKey(id);}
    static Live status(String id){return active.get(id);}
    static boolean any(){return !active.isEmpty();}
    static boolean reserve(Live live,int limit){
        synchronized(active){
            int count=0;
            for(Live other:active.values())if(other.running&&!other.seeding)count++;
            if(!Rules.slot(count,limit))return false;
            live.running=true;return true;
        }
    }
    static void pauseAll(Policy policy){
        policy.clearQueue();
        for(Live l:active.values())pause(l.id);
    }
    static void pause(String id){
        Live current=active.get(id);if(current!=null){current.manual=true;current.info="Остановка…";}
    }
    private final ExecutorService pool=Executors.newFixedThreadPool(Limits.PARALLEL.max+2);
    private final ArrayList<Live> queue=new ArrayList<>();
    private final Handler main=new Handler(Looper.getMainLooper());
    private volatile boolean destroyed;
    private Jobs jobs;
    private Policy policy;
    private NotificationManager notices;
    private final Runnable tick=this::pump;
    private final SharedPreferences.OnSharedPreferenceChangeListener change=(p,key)->{
        if("wifi".equals(key)&&!destroyed)for(Live l:queue)if(l.running&&!l.copying)l.hold=true;
    };
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){
        super.onCreate();jobs=new Jobs(this);policy=new Policy(this);policy.prefs.registerOnSharedPreferenceChangeListener(change);
        notices=getSystemService(NotificationManager.class);
        notices.createNotificationChannel(new NotificationChannel(CH,"Торренты",NotificationManager.IMPORTANCE_LOW));
    }
    private Notification note(String text,boolean running){
        PendingIntent open=PendingIntent.getActivity(this,22,new Intent(this,Torrents.class)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=new Notification.Builder(this,CH).setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Атлас One • Торренты").setContentText(text).setContentIntent(open)
            .setOnlyAlertOnce(true).setOngoing(running).setAutoCancel(!running).setVisibility(Notification.VISIBILITY_PRIVATE);
        if(running){
            PendingIntent pause=PendingIntent.getService(this,23,new Intent(this,Transfer.class).setAction(STOP),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            b.addAction(new Notification.Action.Builder(android.graphics.drawable.Icon.createWithResource(this,android.R.drawable.ic_media_pause),"Пауза для всех",pause).build());
        }
        return b.build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        String action=intent==null?STOP:intent.getAction();
        if(STOP.equals(action)){
            pauseAll(policy);
        }else if(START.equals(action)||SEED.equals(action)){
            String id=intent.getStringExtra("id");
            Jobs.Item item=jobs.get(id);
            if(item!=null&&item.metadata&&(item.done&&!item.needsCopy())==SEED.equals(action)&&!owns(id)){
                try{startForeground(NOTIFY,note("Проверка условий загрузки",true));}
                catch(RuntimeException failure){
                    item.note="Android запретил фоновую передачу";jobs.save(item);
                    if(queue.isEmpty())stopSelf(startId);return START_NOT_STICKY;
                }
                Live live=new Live(item);
                if(active.putIfAbsent(id,live)==null)queue.add(live);
                item.note="Пауза после остановки приложения";jobs.save(item);
            }
        }
        pump();return START_NOT_STICKY;
    }
    private void pump(){
        main.removeCallbacks(tick);if(destroyed)return;
        String why;
        try{why=policy.blocked();}catch(RuntimeException e){why="Не удалось проверить сеть";}
        Map<String,String> plan=QueueForecast.current(policy,why);
        int slots=0,seeds=0;
        for(Live other:active.values())if(other.scheduled){
            slots++;
            if(!plan.getOrDefault(other.id,"").isEmpty()&&!other.copying)other.hold=true;
        }
        for(Iterator<Live> it=queue.iterator();it.hasNext();){
            Live l=it.next();
            if(!l.running&&!why.isEmpty()&&policy.waiting(l.id)&&!l.manual&&!l.seeding){
                it.remove();active.remove(l.id,l);Jobs.Item job=jobs.get(l.id);
                if(job!=null){job.note=why;jobs.save(job);}
                continue;
            }
            if(!l.running&&l.manual){
                it.remove();active.remove(l.id,l);Jobs.Item job=jobs.get(l.id);
                if(job!=null){job.note=job.needsCopy()?"Копирование на паузе":job.done?"Раздача остановлена":"Пауза";jobs.save(job);}
                continue;
            }
            if(l.running){
                if(!plan.getOrDefault(l.id,"").isEmpty()&&!l.copying)l.hold=true;
                if(l.seeding)seeds++;else slots++;
            }
        }
        if(queue.isEmpty()){stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();return;}
        queue.sort(Comparator.comparingLong(x->x.order));
        for(Live l:queue){
            if(l.running||l.manual)continue;
            String reason=plan.getOrDefault(l.id,why);
            if(!reason.isEmpty()){l.info=reason;continue;}
            if(l.seeding?seeds>=2:!Rules.slot(slots,policy.parallel())){l.info=l.seeding?"Заняты 2 раздачи • до освобождения места":"Занято "+slots+" из "+policy.parallel()+" • до завершения или паузы";continue;}
            if(!l.seeding&&!reserve(l,policy.parallel())){l.info="Ожидание свободного места в очереди • лимит "+policy.parallel();continue;}
            if(l.seeding)seeds++;else slots++;
            l.running=true;l.hold=false;l.verified=false;l.info="Подключение";
            pool.execute(()->transfer(this,jobs,policy,l,this::returned));
        }
        try{notices.notify(NOTIFY,note(why.isEmpty()?"Загрузки "+slots+"   •   Раздачи "+seeds+"   •   Всего "+queue.size():why,true));}
        catch(RuntimeException ignored){}
        main.postDelayed(tick,1000);
    }
    interface Completion{void done(Live live,Jobs.Item job,boolean next,boolean complete);}
    static void export(Context context,Jobs jobs,Jobs.Item job,Policy policy,Live live){
        live.info="Копирование и сверка SHA-256";live.copying=true;
        try{
            CopyPlan plan=new CopyPlan(jobs,job);
            int n=plan.copy(Jobs.child(jobs.downloads,job.id),new Storage(context,job.destination,plan),live::stop);
            job.exported=true;job.note="Скопировано и проверено • "+n;
        }catch(Exception failure){
            job.note=live.manual?"Копирование на паузе":"Оригинал сохранён • проверьте носитель";
        }finally{live.copying=false;}
    }
    static void transfer(Context context,Jobs jobs,Policy policy,Live live,Completion callback){
        Jobs.Item job=jobs.get(live.id);boolean again=false,finished=false;
        try{
            if(job==null)throw new IOException("Задание удалено");
            if(live.stop()||live.scheduled&&!policy.waiting(job.id))return;
            if(job.needsCopy()){
                export(context,jobs,job,policy,live);
                finished=job.exported;return;
            }
            boolean seed=job.done;
            File path=seed?TorrentFiles.payload(context,jobs,job):Jobs.child(jobs.staging,job.id);live.path=path;
            if(seed&&!path.isDirectory())throw new IOException("Нет папки с файлами");
            if(!seed&&Jobs.child(jobs.downloads,job.id).exists())throw new IOException("Проверьте готовые файлы в Torrents");
            Engine.Meta meta=jobs.open(job);Selection files=null;
            try(Engine engine=new Engine(policy)){
                if(live.stop()||live.scheduled&&!policy.waiting(job.id))return;
                engine.cap=seed?0:policy.capFor(job);
                boolean wifi=policy.wifi();
                engine.start(meta,path,policy.config(),job.mask,job.sequential,seed);
                live.engine=engine;long saved=0,start=SystemClock.elapsedRealtime(),lastInfo=0;
                int down=-1,up=-1;
                while(!live.stop()){
                    if(live.scheduled&&!policy.waiting(live.id)){live.manual=true;break;}
                    if(wifi!=policy.wifi()||!policy.blocked().isEmpty()){live.hold=true;break;}
                    if(live.scheduled||engine.cap!=(seed?0:policy.capFor(job))){
                        String reason=QueueForecast.current(policy,"").getOrDefault(live.id,"");
                        if(!reason.isEmpty()){live.hold=true;live.info=reason;break;}
                    }
                    int newDown=policy.down(),newUp=policy.up();
                    if(down!=newDown||up!=newUp)engine.limits(down=newDown,up=newUp);
                    long cap=seed?0:policy.capFor(job);
                    if(engine.cap!=cap){
                        engine.cap=cap;if(engine.layout!=null)engine.checkSize();
                    }
                    Engine.Stats s=engine.poll();
                    if(wifi!=policy.wifi()||!policy.blocked().isEmpty()){live.hold=true;break;}
                    long now=SystemClock.elapsedRealtime();
                    live.info=seed&&s.done?"Раздача":s.caption;
                    live.peers=s.peers;live.seeds=s.seeds;live.parts=s.parts;live.rate=s.rate;live.up=s.up;
                    live.average=Rules.average(live.average,s.rate);
                    if(now-lastInfo>5000||lastInfo==0){live.trackers=engine.trackers();lastInfo=now;}
                    if(!seed&&s.total>0){live.total=job.total=s.total;live.have=job.have=s.have;}
                    if(s.name!=null&&!s.name.isEmpty())job.name=Engine.clean(s.name,job.id);
                    if(!seed&&s.done){files=engine.layout;live.verified=true;finished=true;break;}
                    if(seed&&!s.done&&s.total>0&&now-start>15000&&!s.caption.startsWith("Проверка"))
                        throw new IOException("Проверьте исходные файлы. Раздача приостановлена.");
                    if(now-saved>=8000){
                        job.note=seed?"Раздача приостановлена":"Прервано • можно продолжить";jobs.save(job);saved=now;
                    }
                    if(engine.layout==null&&now-start>180000)throw new IOException("Описание не получено за 3 минуты");
                    Thread.sleep(600);
                }
            }finally{live.engine=null;}
            if(finished){
                if(!job.destination.isEmpty()){
                    live.info="Подготовка копии";
                    new CopyPlan(jobs,job).prepare(path,files.rows,live::stop);
                }
                jobs.complete(job);
                if(job.needsCopy())export(context,jobs,job,policy,live);
                again=job.seed&&!live.manual&&!job.needsCopy();
            }else job.note=seed?"Раздача приостановлена":"Пауза";
        }catch(Exception|LinkageError e){
            if(e instanceof InterruptedException)Thread.currentThread().interrupt();
            if(job!=null&&(live.hold||e instanceof InterruptedException||e instanceof InterruptedIOException))
                job.note="Прервано • можно продолжить";
            else if(job!=null)job.note=e.getClass()==IOException.class&&e.getMessage()!=null?e.getMessage():"Ошибка передачи. Проверьте сеть и накопитель.";
        }finally{
            if(job!=null)jobs.save(job);
            if(live.manual||job==null||job.done&&!job.needsCopy())policy.enqueue(live.id,false);
            callback.done(live,job,again,finished&&job!=null&&job.done);
        }
    }
    private void returned(Live live,Jobs.Item job,boolean next,boolean complete){
            main.post(()->{
                live.running=false;live.average=live.rate=live.up=0;
                if(destroyed){active.remove(live.id,live);return;}
                if(complete)try{notices.notify(NOTIFY+1,note(job.note,false));}catch(RuntimeException ignored){}
                if(!live.manual&&(next||live.hold&&!complete)){live.seeding=job!=null&&job.done&&!job.needsCopy();live.info="Проверка условий";}
                else{queue.remove(live);active.remove(live.id,live);}
                pump();
            });
    }
    @Override public void onTimeout(int startId,int type){
        for(Live l:queue)l.hold=true;stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
    }
    @Override public void onDestroy(){
        destroyed=true;main.removeCallbacks(tick);policy.prefs.unregisterOnSharedPreferenceChangeListener(change);
        for(Live l:queue){l.hold=true;if(!l.running)active.remove(l.id,l);}
        pool.shutdownNow();super.onDestroy();
    }
}
