package ru.reliz;
import ru.atlas.one.R;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.*;
public class Reminder extends JobService {
    static void schedule(Desk a,boolean net){
        if(ru.atlas.one.BackgroundPage.paused(a,2)){a.say("Включите фоновую работу в инструментах");return;}
        if(Build.VERSION.SDK_INT>=33&&a.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},50);
        JobScheduler j=a.getSystemService(JobScheduler.class);
        if(j.getPendingJob(712)!=null){j.cancel(712);a.say("Напоминания отключены");return;}
        JobInfo.Builder b=new JobInfo.Builder(712,new ComponentName(a,Reminder.class)).setPeriodic(86400000L);
        if(net)b.setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY);
        a.say(j.schedule(b.build())==1?"Ежедневно до перезагрузки":"Недоступно");
    }
    volatile Thread active;
    public boolean onStartJob(JobParameters p){
        if(ru.atlas.one.BackgroundPage.paused(this,2))return false;
        active=new Thread(()->{
            try{
                SharedPreferences prefs=getSharedPreferences("data.reliz",0);
                Main.check(prefs);
                long now=System.currentTimeMillis();
                if(prefs.getBoolean("weekly",false)&&now-prefs.getLong("digestTime",0)<7*86400000L)return;
                java.util.List<String> entries=new java.util.ArrayList<>();
                SharedPreferences.Editor changes=prefs.edit();
                for(String url:Main.projects(prefs)){
                    String tag=prefs.getString("pending"+url,"");
                    if(tag.isEmpty())continue;
                    changes.remove("pending"+url);
                    if(tag.equals(prefs.getString("skip"+url,""))||tag.equals(prefs.getString(url,""))||prefs.getBoolean("silent"+url,false))continue;
                    entries.add(url.substring(8)+" • "+tag);
                }
                String msg=entries.isEmpty()?"":"Обновления • "+entries.size()+"\n"+String.join("\n",entries);
                if(active==Thread.currentThread()&&!msg.isEmpty()){
                    NotificationManager m=getSystemService(NotificationManager.class);
                    m.createNotificationChannel(new NotificationChannel("events.reliz","Релизы",3));
                    m.notify(712,new Notification.Builder(this,"events.reliz").setContentTitle("Релизы").setContentText(msg).setStyle(new Notification.BigTextStyle().bigText(msg)).setSmallIcon(R.drawable.mod_reliz).setAutoCancel(true).setContentIntent(PendingIntent.getActivity(this,1,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE)).build());
                }
                if(active==Thread.currentThread())changes.putLong("digestTime",now).apply();
            }catch(Exception ignored){}finally{if(active==Thread.currentThread())jobFinished(p,false);}
        });active.start();return true;
    }
    public boolean onStopJob(JobParameters p){Thread t=active;active=null;if(t!=null)t.interrupt();return true;}
}
