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
    static void action(Home h,Playlist.Item item,Guide.Show show){
        long now=System.currentTimeMillis();
        if(show.stop<=now){
            String url=Playlist.archive(item,show.start,show.stop);
            if(url.isEmpty())h.hint("Формат архива не поддерживается");
            else h.play(new Playlist.Item(show.title,url,"Архив"));
            return;
        }
        h.choose(Extras.line(h,show),new String[]{"Смотреть канал","Напоминание о начале","Запланировать запись"},i->{
            if(i==0){h.play(item);return;}
            long confirmed=System.currentTimeMillis();
            if(show.stop<=confirmed){h.hint("Передача уже закончилась");return;}
            if(i==1&&show.start<=confirmed){h.hint("Передача уже идёт");return;}
            if(i==1&&Build.VERSION.SDK_INT>=33&&h.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0){
                h.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},12);h.hint("После разрешения выберите передачу ещё раз");return;
            }
            if(i==2&&Extras.conflict(h,show))return;PersistableBundle b=new PersistableBundle();b.putLong("start",show.start);
            b.putString("name",item.title+" • "+Extras.line(h,show));b.putString("url",item.url);
            b.putInt("profile",h.profile);b.putBoolean("rec",i==2);b.putLong("end",show.stop);
            long delay=Math.max(0,show.start-confirmed);
            JobInfo.Builder job=new JobInfo.Builder(0x40000000 | (UUID.randomUUID().hashCode() & 0x3fffffff),new ComponentName(h,Schedule.class))
                .setExtras(b).setMinimumLatency(delay).setOverrideDeadline(delay+10000);
            if(i==2)job.setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY);
            int r;
            try{r=h.getSystemService(JobScheduler.class).schedule(job.build());}
            catch(RuntimeException unavailable){h.hint("Планировщик недоступен или достигнут лимит заданий");return;}
            h.hint(r==1?"Добавлено. Android может отложить запуск или прервать запись":"Не удалось запланировать");
        });
    }
    static void list(Home h){
        JobScheduler jobs=h.getSystemService(JobScheduler.class);
        List<JobInfo> all=new ArrayList<>(jobs.getAllPendingJobs());
        all.removeIf(j->!j.getService().equals(new ComponentName(h,Schedule.class))||j.getExtras().getInt("profile")!=h.profile);
        if(all.isEmpty()){h.hint("Удерживайте канал и выберите передачу в программе");return;}
        h.choose("Выберите для отмены",all.stream().map(j->(j.getExtras().getBoolean("rec")?"● ":"○ ")+j.getExtras().getString("name")).toArray(String[]::new),i->jobs.cancel(all.get(i).getId()));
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
            NotificationManager nm=getSystemService(NotificationManager.class);
            nm.createNotificationChannel(new NotificationChannel("tv","Телепрограмма",NotificationManager.IMPORTANCE_HIGH));
            PendingIntent intent=PendingIntent.getActivity(this,0,new Intent(this,Home.class),PendingIntent.FLAG_IMMUTABLE);
            nm.notify(params.getJobId(),new Notification.Builder(this,"tv").setContentTitle("Начало передачи")
                .setContentText(b.getString("name")).setSmallIcon(R.drawable.wave).setAutoCancel(true).setContentIntent(intent).build());
            return false;
        }
        if(running!=null)return false;
        java.io.File root=getExternalFilesDir(Environment.DIRECTORY_MOVIES);if(root==null)root=getFilesDir();
        java.io.File dir=profile==0?root:new java.io.File(root,lib);dir.mkdirs();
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
            timer.postDelayed(()->{if(running==params)finishJob();},Math.max(0,b.getLong("end")-System.currentTimeMillis()));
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
