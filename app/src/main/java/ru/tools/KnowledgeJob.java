package ru.tools;

import android.app.job.*;
import android.content.*;
import android.os.*;
import java.util.*;
import static ru.tools.KnowledgeStore.*;

public final class KnowledgeJob extends JobService {
    static final int ID=430026;
    static final String PREF="atlas.knowledge.43";
    private volatile Thread worker;
    static boolean schedule(Context context,int days){
        JobScheduler manager=context.getSystemService(JobScheduler.class);
        if(manager==null)return false;
        try{
            if(days==0)manager.cancel(ID);
            else{
                if(days!=1&&days!=7)return false;
                JobInfo job=new JobInfo.Builder(ID,new ComponentName(context,KnowledgeJob.class))
                    .setPersisted(true).setPeriodic(days*86400000L).setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                    .setRequiresBatteryNotLow(true).setRequiresStorageNotLow(true).build();
                if(manager.schedule(job)!=JobScheduler.RESULT_SUCCESS)return false;
            }
            context.getSharedPreferences(PREF,0).edit().putInt("days",days).apply();return true;
        }catch(RuntimeException failed){return false;}
    }
    interface Fetch { String read(String title,String lang)throws Exception; }
    static String refresh(Context c,Fetch remote)throws Exception{
        SharedPreferences pref=c.getSharedPreferences(PREF,0);
        int count=0,errors=0,changed=0;
        try(KnowledgeStore store=new KnowledgeStore(c)){
            List<Doc> docs=store.list();
            docs.removeIf(d->!"wiki".equals(d.type));docs.sort(Comparator.comparing(d->d.id));
            int index=pref.getInt("cursor",0);
            while(count<Math.min(10,docs.size())&&!Thread.currentThread().isInterrupted()){
                Doc ref=docs.get((index+count)%docs.size());count++;
                Doc d=store.get(ref.id);if(d==null)continue;
                try{
                    String body=remote.read(d.title,d.source);
                    if(!body.equals(d.body)&&store.refresh(d,body))changed++;
                }catch(Exception e){errors++;}
            }
            pref.edit().putInt("cursor",docs.isEmpty()?0:(index+count)%docs.size()).apply();
        }
        String result=new Date().toString()+"\nПроверено · "+count+"   Обновлено · "+changed+"   Ошибок · "+errors;
        pref.edit().putString("last",result).apply();return result;
    }
    @Override public boolean onStartJob(JobParameters params){
        if(getSharedPreferences(PREF,0).getInt("days",0)==0)return false;
        worker=new Thread(()->{
            boolean retry=false;
            try{refresh(this,KnowledgeNet::download);}catch(Exception e){retry=true;}
            Thread current=Thread.currentThread();boolean again=retry;
            new Handler(Looper.getMainLooper()).post(()->{if(worker==current){worker=null;jobFinished(params,again);}});
        },"AtlasKnowledge");worker.start();return true;
    }
    @Override public boolean onStopJob(JobParameters params){
        Thread old=worker;worker=null;if(old!=null)old.interrupt();return true;
    }
}
