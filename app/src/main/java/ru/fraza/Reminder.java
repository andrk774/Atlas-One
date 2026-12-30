package ru.fraza;
import ru.atlas.one.R;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.*;
public class Reminder extends JobService {
    static void schedule(Desk a,boolean net){
        if(ru.atlas.one.BackgroundPage.paused(a,1)){a.say("Включите фоновую работу в инструментах");return;}
        if(Build.VERSION.SDK_INT>=33&&a.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},50);
        JobScheduler j=a.getSystemService(JobScheduler.class);
        if(j.getPendingJob(711)!=null){j.cancel(711);a.say("Напоминания отключены");return;}
        JobInfo.Builder b=new JobInfo.Builder(711,new ComponentName(a,Reminder.class)).setPeriodic(86400000L);
        if(net)b.setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY);
        a.say(j.schedule(b.build())==1?"Ежедневно до перезагрузки":"Недоступно");
    }
    volatile Thread active;
    public boolean onStartJob(JobParameters p){
        if(ru.atlas.one.BackgroundPage.paused(this,1))return false;
        active=new Thread(()->{
            try{
                String owner;
                SharedPreferences store;
                synchronized(ru.atlas.one.LocalUsers.class){
                    owner=ru.atlas.one.LocalUsers.active(this);
                    store=ru.atlas.one.LocalUsers.prefs(this,"data.fraza");
                }
                String msg=Main.check(store);
                synchronized(ru.atlas.one.LocalUsers.class){
                    if(owner.equals(ru.atlas.one.LocalUsers.active(this))&&active==Thread.currentThread()&&!msg.isEmpty()){
                        NotificationManager m=getSystemService(NotificationManager.class);
                        m.createNotificationChannel(new NotificationChannel("events.fraza","Фраза",3));
                        m.notify(711,new Notification.Builder(this,"events.fraza").setContentTitle("Фраза").setContentText(msg).setSmallIcon(R.drawable.mod_fraza).setAutoCancel(true).setContentIntent(PendingIntent.getActivity(this,1,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE)).build());
                    }
                }
            }catch(Exception ignored){}finally{if(active==Thread.currentThread())jobFinished(p,false);}
        });active.start();return true;
    }
    public boolean onStopJob(JobParameters p){Thread t=active;active=null;if(t!=null)t.interrupt();return true;}
}
