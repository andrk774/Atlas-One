package ru.volna;

import android.app.job.*;
import android.content.*;
import android.net.*;
import android.os.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import ru.atlas.Lights;

/** Daily WLED jobs. Each rule owns two alternating IDs so completion cannot cancel the next run. */
public final class LightJob extends JobService {
    static final int BASE=842160,COUNT=8;
    private final Map<Integer,Thread> running=new HashMap<>();
    static long next(long now,int hour,int minute){
        if(hour<0||hour>23||minute<0||minute>59)throw new IllegalArgumentException();
        Calendar t=Calendar.getInstance();t.setTimeInMillis(now);
        t.set(Calendar.HOUR_OF_DAY,hour);t.set(Calendar.MINUTE,minute);
        t.set(Calendar.SECOND,0);t.set(Calendar.MILLISECOND,0);
        if(t.getTimeInMillis()<=now)t.add(Calendar.DATE,1);
        return t.getTimeInMillis();
    }
    static String title(JSONObject rule){
        return String.format(Locale.ROOT,"%02d:%02d  ·  %s\n%s",rule.optInt("hour"),rule.optInt("minute"),
            rule.optBoolean("on")?"Включить":"Выключить",rule.optString("name"));
    }
    static boolean fresh(long now,long target){return now>=target&&now-target<=15*60_000L;}
    static synchronized void create(Context c,String selection,boolean on,int hour,int minute)throws Exception{
        LightStore store=new LightStore(c);
        List<String> devices=store.targets(selection);
        if(devices.isEmpty())throw new IllegalArgumentException();
        for(String d:devices)if(!LightStore.wled(d))throw new IllegalArgumentException();
        int n=0;while(n<COUNT&&store.db.contains("daily"+n))n++;
        if(n==COUNT)throw new IllegalStateException();
        JSONObject r=new JSONObject().put("uid",UUID.randomUUID().toString()).put("hour",hour).put("minute",minute)
            .put("on",on).put("label",selection).put("name",store.label(selection)).put("devices",new JSONArray(devices));
        store.db.edit().putString("daily"+n,r.toString()).remove("result"+n).apply();
        try{plan(c,n,0,r);}catch(Exception e){cancel(c,n);throw e;}
    }
    private static synchronized void plan(Context c,int slot,int side,JSONObject rule)throws Exception{
        String key="daily"+slot;
        if(!rule.toString().equals(new LightStore(c).db.getString(key,"")))return;
        long now=System.currentTimeMillis(),target=next(now,rule.getInt("hour"),rule.getInt("minute"));
        PersistableBundle extras=new PersistableBundle();
        extras.putString("uid",rule.getString("uid"));extras.putLong("target",target);
        JobInfo job=new JobInfo.Builder(BASE+2*slot+side,new ComponentName(c,LightJob.class))
            .setPersisted(true).setMinimumLatency(target-now).setOverrideDeadline(target-now+60000).setExtras(extras).build();
        if(c.getSystemService(JobScheduler.class).schedule(job)!=JobScheduler.RESULT_SUCCESS)throw new IllegalStateException();
    }
    static synchronized void cancel(Context c,int n){
        new LightStore(c).db.edit().remove("daily"+n).remove("result"+n).apply();
        JobScheduler jobs=c.getSystemService(JobScheduler.class);
        jobs.cancel(BASE+2*n);jobs.cancel(BASE+2*n+1);
    }
    @Override public boolean onStartJob(JobParameters p){
        int job=p.getJobId(),slot=(job-BASE)/2;
        if(job<BASE||slot>=COUNT)return false;
        LightStore store=new LightStore(this);
        String key="daily"+slot,raw=store.db.getString(key,"");
        JSONObject rule;
        try{
            rule=new JSONObject(raw);
            if(!rule.getString("uid").equals(p.getExtras().getString("uid")))return false;
        }catch(Exception bad){return false;}
        Thread worker=new Thread(()->{
            String report="Пропущено";
            boolean planned=false;
            try{
                plan(this,slot,1-(job-BASE)%2,rule);planned=true;
                ConnectivityManager cm=getSystemService(ConnectivityManager.class);
                NetworkCapabilities active=cm.getNetworkCapabilities(cm.getActiveNetwork());
                if(ru.atlas.one.BackgroundPage.paused(this,4))report="Пауза модуля";
                else if(!fresh(System.currentTimeMillis(),p.getExtras().getLong("target")))report="Время прошло";
                else if(active==null||!active.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))report="Нет Wi-Fi";
                else{
                    JSONArray original=rule.getJSONArray("devices");
                    int done=0;StringBuilder failures=new StringBuilder();
                    for(int i=0;i<original.length();i++){
                        if(Thread.currentThread().isInterrupted()||!raw.equals(store.db.getString(key,"")))break;
                        String d=original.getString(i);
                        int before=done;
                        if(!store.targets(rule.getString("label")).contains(d)||!LightStore.wled(d))continue;
                        try{
                            boolean on=rule.getBoolean("on");
                            if(LightBatch.apply(d,new JSONObject().put("on",on),Lights::exchange)==LightBatch.Status.CONFIRMED)done++;
                        }catch(Exception ignored){}
                        if(done==before)failures.append("\nНе подтверждено · ").append(store.label(d));
                    }
                    report="Подтверждено "+done+" из "+original.length()+failures;
                }
            }catch(Exception error){report=planned?"Ошибка соединения":"Повтор не запланирован";}
            String text=report;Thread current=Thread.currentThread();
            new Handler(Looper.getMainLooper()).post(()->{
                if(running.get(job)!=current)return;
                if(raw.equals(store.db.getString(key,"")))store.db.edit().putString("result"+slot,text).apply();
                running.remove(job);jobFinished(p,false);
            });
        },"atlas-led-clock");
        running.put(job,worker);worker.start();return true;
    }
    @Override public boolean onStopJob(JobParameters p){
        Thread t=running.remove(p.getJobId());if(t!=null)t.interrupt();return false;
    }
}
