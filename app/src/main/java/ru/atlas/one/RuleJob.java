package ru.atlas.one;

import android.app.job.*;
import android.content.*;
import android.net.*;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

public final class RuleJob extends JobService {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Map<Integer,Future<?>> pending=new HashMap<>();
    static boolean schedule(Context c,int slot,int code){
        if(BackgroundPage.paused(c,0))return false;
        int period=code/10000;
        try{
            JobInfo.Builder b=new JobInfo.Builder(RulesPage.BASE+slot,new ComponentName(c,RuleJob.class));
            b.setPersisted(true);
            b.setPeriodic(RulesPage.MINUTES[period]*60000L);
            if(c.getSystemService(JobScheduler.class).schedule(b.build())!=JobScheduler.RESULT_SUCCESS)return false;
            c.getSharedPreferences("atlas.rules",0).edit().putLong("due"+slot,System.currentTimeMillis()+RulesPage.MINUTES[period]*60000L).apply();
            return true;
        }catch(RuntimeException ex){return false;}
    }
    public static void recover(Context c){
        SharedPreferences prefs=c.getSharedPreferences("atlas.rules",0);
        for(int i=0;i<6;i++){
            int code=prefs.getInt("rule"+i,0);
            JobScheduler scheduler=c.getSystemService(JobScheduler.class);
            JobInfo existing=scheduler.getPendingJob(RulesPage.BASE+i);
            if(code<10000||BackgroundPage.paused(c,0)){if(existing!=null)scheduler.cancel(RulesPage.BASE+i);continue;}
            if(existing==null||!existing.isPersisted()||existing.getIntervalMillis()!=RulesPage.MINUTES[code/10000]*60000L)
                schedule(c,i,code);
        }
    }
    @Override public boolean onStartJob(JobParameters params){
        int slot=params.getJobId()-RulesPage.BASE;
        int value=getSharedPreferences("atlas.rules",0).getInt("rule"+slot,0);
        if(value<10000||BackgroundPage.paused(this,0))return false;
        FutureTask<Void> f=new FutureTask<Void>(()->{
            SharedPreferences db=getSharedPreferences("atlas.rules",0);
            if(value!=db.getInt("rule"+slot,0)||BackgroundPage.paused(this,0))return null;
            long now=System.currentTimeMillis(),due=db.getLong("due"+slot,0);
            db.edit().putLong("due"+slot,now+RulesPage.MINUTES[value/10000]*60000L).apply();
            evaluate(this,slot,value/1000%10,value/100%10,db.getInt("else"+slot,0),
                due==0?"Срок неизвестен":"Задержка относительно плана · "+Math.max(0,now-due)/1000+" с");
            return null;
        }){
            @Override protected void done(){getMainExecutorCompat().execute(()->{
                if(pending.remove(slot,this)&&!isCancelled())jobFinished(params,false);
            });}
        };
        pending.put(slot,f);worker.execute(f);return true;
    }
    private Executor getMainExecutorCompat(){return cmd->new Handler(Looper.getMainLooper()).post(cmd);}
    @Override public boolean onStopJob(JobParameters p){
        Future<?> f=pending.remove(p.getJobId()-RulesPage.BASE);if(f!=null)f.cancel(true);return false;
    }
    @Override public void onDestroy(){worker.shutdownNow();super.onDestroy();}
    static boolean allowed(String key){
        return key.matches("theme|accent|font|motion|columns|order|(?:pin|hide)\\.[A-Z_]+");
    }
    static void restore(Context c)throws Exception{
        JSONObject obj=new JSONObject(c.getSharedPreferences("atlas.rules",0).getString("desktop",""));
        SharedPreferences.Editor e=c.getSharedPreferences("atlas.one.launcher",0).edit();
        Iterator<String> keys=obj.keys();
        while(keys.hasNext()){
            String key=keys.next();if(!allowed(key))continue;
            Object v=obj.get(key);
            if(v==JSONObject.NULL)e.remove(key);
            else if(v instanceof Integer)e.putInt(key,(Integer)v);
            else if(v instanceof Boolean)e.putBoolean(key,(Boolean)v);
            else if(v instanceof String)e.putString(key,(String)v);
        }
        e.apply();
    }
    static String perform(Context c,int condition,int task)throws Exception{
        return perform(c,condition,task,0);
    }
    static String perform(Context c,int condition,int task,int otherwise)throws Exception{
        BatteryManager bm=c.getSystemService(BatteryManager.class);
        int battery=bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
        NetworkCapabilities net=cm.getNetworkCapabilities(cm.getActiveNetwork());
        boolean wifi=net!=null&&net.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        if(!RulesPage.matches(condition,wifi,bm.isCharging(),battery)){
            if(otherwise<1||otherwise>3)return "Пропуск • условие не выполнено";
            return "Иначе · "+perform(c,0,otherwise-1,0);
        }
        if(task==0)return "Заряд "+(battery<0?"—":battery+"%")+" · Wi-Fi "+(wifi?"да":"нет")+" · свободно "+c.getFilesDir().getUsableSpace()/1048576+" МиБ";
        if(task==1){
            File base=new File(c.getNoBackupFilesDir(),"snapshots");
            File[] files=base.listFiles((d,n)->n.endsWith(".json"));int good=0,bad=0;
            if(files!=null)for(File item:files){
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                try(InputStream in=new FileInputStream(new File(base,item.getName().replace(".json","")))){
                    String sha=new JSONObject(new String(java.nio.file.Files.readAllBytes(item.toPath()),"UTF-8")).getString("sha");
                    if(sha.equals(DocumentsPage.digest(in,null)))good++;else bad++;
                }catch(Exception e){bad++;}
            }
            return "Снимков проверено "+(good+bad)+" · ошибок "+bad;
        }
        if(task==2){
            JSONObject out=new JSONObject();Map<String,?> settings=c.getSharedPreferences("atlas.one.launcher",0).getAll();
            for(String key:"theme accent font motion columns order".split(" "))out.put(key,JSONObject.NULL);
            for(Section s:Section.values()){out.put("hide."+s.name(),JSONObject.NULL);out.put("pin."+s.name(),JSONObject.NULL);}
            for(String key:settings.keySet())if(allowed(key))out.put(key,settings.get(key));
            if(!c.getSharedPreferences("atlas.rules",0).edit().putString("desktop",out.toString()).commit())throw new IOException();
            return "Сохранены настройки рабочего стола";
        }
        return "Условие выполнено";
    }
    static synchronized String evaluate(Context c,int n,int cond,int op){
        return evaluate(c,n,cond,op,c.getSharedPreferences("atlas.rules",0).getInt("else"+n,0));
    }
    static synchronized String evaluate(Context c,int n,int cond,int op,int otherwise){
        return evaluate(c,n,cond,op,otherwise,"Вручную");
    }
    private static synchronized String evaluate(Context c,int n,int cond,int op,int otherwise,String timing){
        String result;
        try{result=perform(c,cond,op,otherwise);}catch(Exception ex){result="Ошибка • "+ex.getClass().getSimpleName();}
        SharedPreferences db=c.getSharedPreferences("atlas.rules",0);
        String log=java.text.DateFormat.getDateTimeInstance().format(new Date())+" · "+(n+1)+" · "+timing+"\n"+result+"\n\n"+db.getString("log","");
        db.edit().putString("log",log.substring(0,Math.min(6000,log.length()))).apply();return result;
    }
}
