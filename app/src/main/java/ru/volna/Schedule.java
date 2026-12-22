package ru.volna;
import ru.atlas.one.R;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.*;
import java.util.*;
import android.net.Uri;
import org.videolan.libvlc.*;

public class Schedule extends JobService {
    static Guide.Show window(Guide.Show show,long now,int padding){
        int before=padding==1?2:padding==2?5:0;
        int after=padding==1?5:padding==2?10:0;
        return new Guide.Show(Math.max(now,show.start-before*60000L),show.stop+after*60000L,show.title);
    }
    static void action(Home h,Playlist.Item item,Guide.Show show){
        long now=System.currentTimeMillis();
        if(show.stop<=now){
            String url=Playlist.archive(item,show.start,show.stop);
            if(url.isEmpty())h.hint("Формат архива не поддерживается");
            else h.play(new Playlist.Item(show.title,url,"Архив"));
            return;
        }
        h.choose(Extras.line(h,show),new String[]{"Смотреть канал","Напоминание о начале","Запланировать запись","Описание","Оценить место для записи"},i->{
            if(i==3){h.hint(h.flag("sports")?"Описание скрыто":show.description.isEmpty()?"Нет описания":show.description);return;}
            if(i==4){
                String key="bitrate/"+Playlist.token(item.url);
                int rate=h.prefs().getInt(key,0);
                h.ask(rate==0?"Битрейт неизвестен • кбит/с":"Битрейт • "+rate+" кбит/с","Например, 4000",s->{
                    try{
                        int kbps=Integer.parseInt(s);
                        if(kbps<=0||kbps>1000000)throw new NumberFormatException();
                        h.prefs().edit().putInt(key,kbps).apply();
                        long ms=Math.max(0,show.stop-Math.max(System.currentTimeMillis(),show.start));
                        new ru.tools.FieldDialog(h).setTitle("Оценка записи").setMessage("Без дополнительных минут • "+ms/60000+" мин\nС запасом 15% • "+Dvr.estimate(kbps,ms)+" МиБ\nСвободно • "+(h.recordings().getUsableSpace()>>20)+" МиБ").setPositiveButton("Закрыть",null).show();
                    }catch(NumberFormatException invalid){h.hint("Введите битрейт до 1 000 000 кбит/с");}
                });return;
            }
            if(i==0){h.play(item);return;}
            long confirmed=System.currentTimeMillis();
            if(show.stop<=confirmed){h.hint("Передача уже закончилась");return;}
            if(i==1&&show.start<=confirmed){h.hint("Передача уже идёт");return;}
            if(i==1&&Build.VERSION.SDK_INT>=33&&h.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0){
                h.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},12);h.hint("После разрешения выберите передачу ещё раз");return;
            }
            if(i==2)h.choose("Запас времени для записи",new String[]{"По расписанию","2 мин до и 5 мин после","5 мин до и 10 мин после"},
                padding->schedule(h,item,show,true,padding));
            else schedule(h,item,show,false,0);
        });
    }
    static void schedule(Home h,Playlist.Item item,Guide.Show show,boolean record,int padding){
        if(h.kids())return;
        long now=System.currentTimeMillis();
        if(show.stop<=now){h.hint("Передача уже закончилась");return;}
        Guide.Show slot=window(show,now,padding);
        if(record&&(!Playlist.valid(item.url)||blocked(h,item,show,slot,now,padding)||Extras.conflict(h,slot)))return;
        PersistableBundle b=new PersistableBundle();
        b.putLong("start",slot.start);b.putLong("end",slot.stop);
        b.putLong("airing",show.start);
        b.putString("name",item.title+" • "+Extras.line(h,slot));
        if(record)b.putString("url",item.url);
        b.putInt("profile",h.profile);b.putBoolean("rec",record);
        long delay=slot.start-now;
        JobInfo.Builder job=new JobInfo.Builder(0x40000000 | (UUID.randomUUID().hashCode() & 0x3fffffff),new ComponentName(h,Schedule.class))
            .setExtras(b).setMinimumLatency(delay).setOverrideDeadline(delay+10000);
        if(record)job.setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY);
        int r;
        try{r=h.getSystemService(JobScheduler.class).schedule(job.build());}
        catch(RuntimeException unavailable){h.hint("Планировщик недоступен или достигнут лимит заданий");return;}
        h.hint(r==1?"Добавлено. Android может отложить запуск или прервать запись":"Не удалось запланировать");
    }
    static PersistableBundle overlap(List<PersistableBundle> jobs,Guide.Show slot){
        for(PersistableBundle b:jobs)if(b.getLong("start")<slot.stop&&b.getLong("end")>slot.start)return b;
        return null;
    }
    private static boolean blocked(Home h,Playlist.Item item,Guide.Show show,Guide.Show slot,long now,int padding){
        List<PersistableBundle> jobs=new ArrayList<>();
        ComponentName service=new ComponentName(h,Schedule.class);
        for(JobInfo job:h.getSystemService(JobScheduler.class).getAllPendingJobs()){
            PersistableBundle b=job.getExtras();
            if(!service.equals(job.getService())||!b.getBoolean("rec"))continue;
            if(item.url.equals(b.getString("url"))&&b.getLong("airing",b.getLong("start"))==show.start
                &&b.getLong("end")>=show.stop){
                h.hint("Запись этого эфира уже запланирована");return true;
            }
            jobs.add(b);
        }
        PersistableBundle busy=overlap(jobs,slot);
        if(busy==null)return false;
        int profile=h.profile;
        String message=timeline(slot.start,slot.stop)+"\nЗанято\n"+timeline(busy.getLong("start"),busy.getLong("end"));
        ru.tools.FieldDialog dialog=new ru.tools.FieldDialog(h).setTitle("Пересечение записей");
        if(padding>0&&overlap(jobs,window(show,now,0))==null)
            dialog.setNeutralButton("Без запаса",(d,n)->{if(profile==h.profile)schedule(h,item,show,true,0);});
        for(Guide.Show repeat:h.guide.find(item)){
            if(repeat.start<show.stop||repeat.start<=now||!show.sameProgramme(repeat))continue;
            Guide.Show alternative=window(repeat,now,padding);
            if(overlap(jobs,alternative)!=null)continue;
            dialog.setMessage(message+"\nВозможный повтор на этом канале\n"+Extras.line(h,repeat)
                +"\nЗаписать его с выбранным запасом времени? Другие задания сохранятся.")
                .setPositiveButton("Записать повтор",(d,n)->{
                    if(profile!=h.profile||!h.guide.find(item).contains(repeat)||System.currentTimeMillis()>=repeat.start){
                        h.hint("Расписание изменилось. Проверьте программу ещё раз.");return;
                    }
                    schedule(h,item,repeat,true,padding);
                }).setNegativeButton("Отмена",null).show();
            return true;
        }
        dialog.setMessage(message+"\nСвободный повтор не найден. Задания сохранены.")
            .setNegativeButton("Закрыть",null).show();
        return true;
    }
    static String timeline(long start,long end){
        java.time.ZoneId zone=java.time.ZoneId.systemDefault();
        StringBuilder label=new StringBuilder(Guide.localTime(start,zone,true)+" – "+Guide.localTime(end,zone,true));
        if(end<=start)return label.toString();
        java.time.ZonedDateTime hour=java.time.Instant.ofEpochMilli(start).atZone(zone).truncatedTo(java.time.temporal.ChronoUnit.HOURS);
        java.time.LocalDate date=null;
        char[] line=new char[24];
        // The interval is half-open. Iterate real hours so skipped/repeated local hours follow DST.
        for(int i=0;hour.toInstant().toEpochMilli()<end;i++,hour=hour.plusHours(1)){
            if(i==72){label.append("\n").append(line);return label.append("\n…").toString();}
            if(!hour.toLocalDate().equals(date)){
                if(date!=null)label.append("\n").append(line);
                date=hour.toLocalDate();
                Arrays.fill(line,'·');
            }
            line[hour.getHour()]='▰';
        }
        return label.append("\n").append(line).toString();
    }
    static void list(Home h){
        JobScheduler jobs=h.getSystemService(JobScheduler.class);
        List<JobInfo> all=new ArrayList<>(jobs.getAllPendingJobs());
        all.removeIf(j->!j.getService().equals(new ComponentName(h,Schedule.class))||j.getExtras().getInt("profile")!=h.profile);
        if(all.isEmpty()){h.hint("Удерживайте канал и выберите передачу в программе");return;}
        all.sort(Comparator.comparingLong(j->j.getExtras().getLong("start")));
        h.choose("Календарь • выберите для отмены",all.stream().map(j->timeline(j.getExtras().getLong("start"),j.getExtras().getLong("end"))+"\n"+(j.getExtras().getBoolean("rec")?"● ":"○ ")+j.getExtras().getString("name")).toArray(String[]::new),i->{
            JobInfo j=all.get(i);
            new ru.tools.FieldDialog(h).setTitle("Отменить задание?").setMessage(j.getExtras().getString("name"))
                .setNegativeButton("Назад",null).setPositiveButton("Отменить задание",(dialog,n)->jobs.cancel(j.getId())).show();
        });
    }
    final Handler timer=new Handler(Looper.getMainLooper());
    MediaPlayer p;
    LibVLC engine;
    JobParameters running;
    public boolean onStartJob(JobParameters params){
        if(ru.atlas.one.BackgroundPage.paused(this,5))return false;
        PersistableBundle b=params.getExtras();long left=b.getLong("end")-System.currentTimeMillis();
        if(left<=0)return false;
        int profile=b.getInt("profile");
        String lib=profile==0?"library":"library"+profile;
        if(getSharedPreferences(lib,0).contains("pin"))return false;
        if(!b.getBoolean("rec")){
            if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=0)return false;
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("tv","Телепрограмма",NotificationManager.IMPORTANCE_HIGH));
            PendingIntent intent=PendingIntent.getActivity(this,0,new Intent(this,Home.class),PendingIntent.FLAG_IMMUTABLE);
            nm.notify(params.getJobId(),new Notification.Builder(this,"tv").setContentTitle("Начало передачи")
                .setContentText(b.getString("name")).setSmallIcon(R.drawable.wave).setAutoCancel(true).setContentIntent(intent).build());
            return false;
        }
        if(running!=null||!Playlist.valid(b.getString("url"))||Dvr.active.containsKey(b.getString("url"))||
            Dvr.active.size()>=getSharedPreferences(lib,0).getInt("streams",3))return false;
        java.io.File root=getExternalFilesDir(Environment.DIRECTORY_MOVIES);if(root==null)root=getFilesDir();
        java.io.File dir=profile==0?root:new java.io.File(root,lib);dir.mkdirs();
        if(!dir.isDirectory()||dir.getUsableSpace()<Dvr.RESERVE)return false;
        running=params;
        try{
            engine=new LibVLC(this);p=new MediaPlayer(engine);
            Media media=new Media(engine,Uri.parse(b.getString("url")));
            try{media.addOption(":vout=dummy");media.addOption(":aout=dummy");p.setMedia(media);}
            finally{media.release();}
            p.setEventListener(e->{
                if(running!=params)return;
                if(e.type==MediaPlayer.Event.Playing){p.setVolume(0);if(!p.record(dir.getAbsolutePath()))finishJob();}
                if(e.type==MediaPlayer.Event.EndReached||e.type==MediaPlayer.Event.EncounteredError)finishJob();
            });
            p.play();
            Runnable check=new Runnable(){
                public void run(){
                    if(running!=params)return;
                    long remaining=b.getLong("end")-System.currentTimeMillis();
                    if(remaining<=0||dir.getUsableSpace()<Dvr.RESERVE)finishJob();
                    else timer.postDelayed(this,Math.min(remaining,10000));
                }
            };
            timer.post(check);
            return true;
        }catch(Exception|LinkageError e){release();return false;}
    }
    void finishJob(){JobParameters job=running;release();if(job!=null)jobFinished(job,false);}
    void release(){
        timer.removeCallbacksAndMessages(null);running=null;
        MediaPlayer previous=p;p=null;Dvr.closePlayer(previous);
        if(engine!=null){try{engine.release();}catch(RuntimeException|LinkageError ignored){}engine=null;}
    }
    static boolean matches(JobParameters running,JobParameters stopped){
        return running!=null&&stopped!=null&&running.getJobId()==stopped.getJobId();
    }
    public boolean onStopJob(JobParameters job){if(matches(running,job))release();return false;}
    public void onDestroy(){release();super.onDestroy();}
}
