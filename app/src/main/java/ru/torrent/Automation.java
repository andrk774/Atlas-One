package ru.torrent;

import ru.atlas.one.Limits;

import android.app.job.*;
import android.content.*;
import android.os.*;
import java.util.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Opt-in periodic scheduling. No wake locks or exact alarms. */
public final class Automation extends JobService {
    static final int ID=9417;
    private volatile Thread worker;
    public static void restoreBackground(Context c)throws IOException{
        Policy policy=new Policy(c);
        if(policy.auto())configure(c,policy);
    }
    static void configure(Context c,Policy p)throws IOException{
        JobScheduler js=c.getSystemService(JobScheduler.class);
        if(ru.atlas.one.BackgroundPage.paused(c,3)){js.cancel(ID);return;}
        if(!p.auto()){
            js.cancel(ID);p.clearQueue();return;
        }
        JobInfo spec=new JobInfo.Builder(ID,new ComponentName(c,Automation.class))
            .setPersisted(true).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setRequiresCharging(p.prefs.getBoolean("plug",false))
            .setPeriodic(15*60*1000L).build();
        if(js.schedule(spec)!=JobScheduler.RESULT_SUCCESS)throw new IOException("Android не принял расписание");
    }
    @Override public boolean onStartJob(JobParameters params){
        Thread task=new Thread(()->{
            Thread owner=Thread.currentThread();
            Policy policy=new Policy(this);Jobs jobs=new Jobs(this);
            String result="Автоматизация выключена";
            try{
                if(policy.auto()){
                    result=policy.blocked();
                    if(result.isEmpty()){
                        String rss="";
                        if(policy.prefs.getBoolean("rss",false)){
                            try{rss="  ·  Добавлено из RSS "+collect(policy,jobs);}
                            catch(Exception ex){rss="  ·  Не удалось прочитать RSS";}
                        }
                        if(worker==owner&&policy.auto()){
                            int n=new ScheduledQueue(policy,jobs,live->Transfer.transfer(this,jobs,policy,live,(l,j,a,f)->{})).run();
                            result="Заданий обработано "+n+rss;
                        }
                    }
                }
            }catch(InterruptedException ex){Thread.currentThread().interrupt();result="Прервано Android";}
            catch(Exception|LinkageError ex){result="Проверьте соединение и условия";}
            if(worker==owner){
                policy.prefs.edit().putString("last",android.text.format.DateFormat.format("dd.MM HH:mm",System.currentTimeMillis())+" • "+result).apply();
                new Handler(Looper.getMainLooper()).post(()->{if(worker==owner){worker=null;jobFinished(params,false);}});
            }
        },"atlas-torrent-job");
        worker=task;task.start();return true;
    }
    @Override public boolean onStopJob(JobParameters params){
        Thread t=worker;worker=null;
        if(t!=null)t.interrupt();return false;
    }
    static List<Sources.Result> preview(Policy policy,String feed,String term,String exclude)throws Exception{
        String xml=new String(Sources.fetch(policy.feedClient(),Tools.feedUrl(feed)),StandardCharsets.UTF_8);
        List<Sources.Result> hits=Sources.parseFeed(xml,term);
        hits.removeIf(r->!Rules.matches(r.name,term,exclude));
        return hits;
    }
    static int collect(Policy policy,Jobs jobs)throws Exception{
        SharedPreferences p=policy.prefs;String feed=p.getString("feed",""),term=p.getString("term","").trim();
        if(!policy.auto()||!p.getBoolean("rss",false)||feed.isEmpty()||term.length()<2)return 0;
        policy.allow();
        return importEntries(policy,jobs,feed,term,preview(policy,feed,term,p.getString("exclude","")),new Reader(){
            public byte[] fetch(String link)throws IOException{return Sources.fetch(policy.feedClient(),link);}
            public Engine.Meta parse(String link,byte[] data)throws IOException{return Engine.parse(link,data);}
        });
    }
    interface Reader {
        byte[] fetch(String link)throws IOException;
        Engine.Meta parse(String link,byte[] data)throws IOException;
    }
    static boolean current(SharedPreferences p,String feed,String term,String exclude){
        return !Thread.currentThread().isInterrupted()&&p.getBoolean("auto",false)&&p.getBoolean("rss",false)
            &&feed.equals(p.getString("feed",""))&&term.equals(p.getString("term",""))
            &&exclude.equals(p.getString("exclude",""));
    }
    static int importEntries(Policy policy,Jobs jobs,String feed,String term,List<Sources.Result> results,Reader reader)throws Exception{
        SharedPreferences p=policy.prefs;
        String exclude=p.getString("exclude","");
        int added=0,checked=0;
        if(results.isEmpty())return 0;
        int start=Math.max(0,p.getInt("feedCursor",0))%results.size(),index=0;
        for(;index<results.size();index++){
            if(!current(p,feed,term,exclude))return added;
            if(added>=Limits.BATCH.read(p)||checked>=15)break;
            Sources.Result r=results.get((start+index)%results.size());
            if(!Rules.matches(r.name,term,exclude))continue;
            policy.allow();
            try{
                boolean magnet=r.link.startsWith("magnet:?");
                if(!magnet)checked++;
                byte[] data=magnet?null:reader.fetch(r.link);
                Engine.Meta meta=reader.parse(magnet?r.link:null,data);
                if(jobs.get(meta.id)!=null||p.getBoolean("seen."+meta.id,false))continue;
                Jobs.Item item=new Jobs.Item(meta);item.fromFeed=true;item.cap=policy.rssCap();
                if(item.cap>0&&meta.bytes>item.cap)continue;
                item.destination=policy.tree();item.note="RSS • ждёт запуска";
                if(!current(p,feed,term,exclude))return added;
                policy.allow();jobs.add(meta,magnet?r.link:null,data,item);
                p.edit().putBoolean("seen."+meta.id,true).apply();policy.enqueue(item.id,true);added++;
            }catch(IOException|IllegalArgumentException ignored){/* Keep going after an invalid enclosure. */}
        }
        p.edit().putInt("feedCursor",index==results.size()?0:(start+index)%results.size()).apply();
        return added;
    }
}
