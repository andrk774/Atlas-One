package ru.reliz;
import ru.atlas.one.R;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.*;
public class Reminder extends JobService {
    static void schedule(Desk a,boolean net){
        if(Build.VERSION.SDK_INT>=33&&a.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},50);
        JobScheduler j=a.getSystemService(JobScheduler.class);
        if(j.getPendingJob(712)!=null){j.cancel(712);a.say("Напоминания отключены");return;}
        JobInfo.Builder b=new JobInfo.Builder(712,new ComponentName(a,Reminder.class)).setPeriodic(86400000L);
        if(net)b.setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY);
        a.say(j.schedule(b.build())==1?"Ежедневно до перезагрузки":"Недоступно");
    }
    volatile Thread active;
    public boolean onStartJob(JobParameters p){
        active=new Thread(()->{
            try{
                String msg=Main.check(getSharedPreferences("data.reliz",0));
                if(active==Thread.currentThread()&&!msg.isEmpty()){
                    NotificationManager m=getSystemService(NotificationManager.class);
                    m.createNotificationChannel(new NotificationChannel("events.reliz","Релизы",3));
                    m.notify(712,new Notification.Builder(this,"events.reliz").setContentTitle("Релизы").setContentText(msg).setSmallIcon(R.drawable.mod_reliz).setAutoCancel(true).setContentIntent(PendingIntent.getActivity(this,1,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE)).build());
                }
            }catch(Exception ignored){}finally{if(active==Thread.currentThread())jobFinished(p,false);}
        });active.start();return true;
    }
    public boolean onStopJob(JobParameters p){Thread t=active;active=null;if(t!=null)t.interrupt();return true;}
}
