package ru.atlas.one;
import android.app.job.*;
import android.content.*;
import android.os.*;
public final class StorageWatch extends JobService {
    static final int ID=275036;
    static boolean low(boolean was,long bytes,long lower,long upper){return was?bytes<upper:bytes<lower;}
    static boolean schedule(Context c,int lower,int upper){
        JobScheduler js=c.getSystemService(JobScheduler.class);
        SharedPreferences p=c.getSharedPreferences("space_watch",0);
        if(lower==0){js.cancel(ID);p.edit().clear().apply();return true;}
        if(lower<1||upper<=lower||upper>1024)return false;
        try{
            JobInfo job=new JobInfo.Builder(ID,new ComponentName(c,StorageWatch.class)).setPeriodic(900000L).build();
            if(js.schedule(job)!=JobScheduler.RESULT_SUCCESS)return false;
            p.edit().putInt("lower",lower).putInt("upper",upper).putBoolean("low",false).apply();return true;
        }catch(RuntimeException e){return false;}
    }
    @Override public boolean onStartJob(JobParameters job){
        SharedPreferences p=getSharedPreferences("space_watch",0);int lower=p.getInt("lower",0);
        if(lower==0)return false;
        long bytes=getFilesDir().getUsableSpace();boolean prev=p.getBoolean("low",false);
        boolean next=low(prev,bytes,(long)lower<<30,(long)p.getInt("upper",lower+1)<<30);
        if(!prev&&next&&!ScheduleTools.notify(this,ID,"Мало свободного места","Осталось менее "+lower+" ГиБ",new Intent(this,RulesPage.class)))return false;
        p.edit().putBoolean("low",next).apply();return false;
    }
    @Override public boolean onStopJob(JobParameters job){return false;}
}
