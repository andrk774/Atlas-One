package ru.atlas;

import android.app.job.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.util.*;

public final class CleanJob extends JobService {
    static final int ID=918022;
    private volatile Thread running,expiry;

    private boolean expire(JobParameters params){
        expiry=new Thread(()->{
            try{new TrashStore(getSharedPreferences("settings",0)).sweep(System.currentTimeMillis());}
            catch(IOException|RuntimeException ignored){/* Retry on the next scheduled run. */}
            Thread current=Thread.currentThread();
            new Handler(Looper.getMainLooper()).post(()->{
                if(expiry!=current)return;
                expiry=null;jobFinished(params,false);
            });
        },"Atlas-Trash");
        expiry.start();return true;
    }
    static boolean schedule(Context context,File folder,int days){
        JobScheduler jobs=context.getSystemService(JobScheduler.class);
        if(jobs==null)return false;
        SharedPreferences prefs=context.getSharedPreferences("settings",0);
        if(days==0){
            jobs.cancel(ID);
            prefs.edit().remove("clean.folder").remove("clean.days").remove("clean.last").apply();
            return true;
        }
        if(days!=1&&days!=7)return false;
        PersistableBundle data=new PersistableBundle();
        data.putString("scope",folder.getPath());
        JobInfo job=new JobInfo.Builder(ID,new ComponentName(context,CleanJob.class))
            .setExtras(data).setRequiresCharging(true).setRequiresBatteryNotLow(true)
            .setPeriodic(days*CleanScan.DAY).setPersisted(true).build();
        if(jobs.schedule(job)!=JobScheduler.RESULT_SUCCESS)return false;
        prefs.edit().putString("clean.folder",folder.getPath()).putInt("clean.days",days).remove("clean.last").apply();
        return true;
    }
    @Override public boolean onStartJob(JobParameters params){
        if(ru.atlas.one.BackgroundPage.paused(this,7))return false;
        if(params.getJobId()==TrashStore.JOB)return expire(params);
        String scope=params.getExtras().getString("scope");
        if(scope==null)return false;
        CleanDevice device=new CleanDevice(this);
        running=new Thread(()->{
            String result;
            try{
                CleanScan scan=device.scan(new File(scope),device);
                result=scan.items.size()+" "+CleanScan.fileWord(scan.items.size())+" для проверки, "+Ops.size(scan.review)+(scan.partial||scan.skipped>0||scan.unreadablePhotos>0?" · частичный обзор":"");
            }catch(Exception e){result="Не удалось проверить папку. Проверьте доступ.";}
            String info=android.text.format.DateFormat.format("dd.MM HH:mm",System.currentTimeMillis())+" · "+result;
            Thread current=Thread.currentThread();
            new Handler(Looper.getMainLooper()).post(()->{
                if(running!=current)return;
                running=null;
                if(scope.equals(device.prefs.getString("clean.folder",null)))device.prefs.edit().putString("clean.last",info).apply();
                jobFinished(params,false);
            });
        },"Atlas-Storage-Report");
        running.start();return true;
    }
    @Override public boolean onStopJob(JobParameters params){
        if(params.getJobId()==TrashStore.JOB){Thread t=expiry;expiry=null;if(t!=null)t.interrupt();return false;}
        Thread t=running;running=null;if(t!=null)t.interrupt();return false;
    }
}
