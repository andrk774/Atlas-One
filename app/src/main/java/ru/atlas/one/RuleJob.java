package ru.atlas.one;

import android.app.job.*;
import android.content.*;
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
        if(!RuleFile.validCode(code))return false;
        int period=code/10000%100;
        if(period==0)return false;
        try{
            JobInfo.Builder b=new JobInfo.Builder(RulesPage.BASE+slot,new ComponentName(c,RuleJob.class));
            b.setPersisted(true);
            b.setPeriodic(RulesPage.MINUTES[period]*60000L);
            if(c.getSystemService(JobScheduler.class).schedule(b.build())!=JobScheduler.RESULT_SUCCESS)return false;
            SharedPreferences prefs=c.getSharedPreferences("atlas.rules",0);
            SharedPreferences.Editor edit=prefs.edit();
            clearState(edit,slot);
            long now=System.currentTimeMillis();
            edit.putLong("due"+slot,now+RulesPage.MINUTES[period]*60000L);
            if(period>=RuleFile.CLOCK){
                RuleFile rule=new RuleFile(code,0);
                record(rule,slot,prefs,edit,now,RuleSignal.read(c,rule.bluetooth()),true);
            }
            edit.apply();
            return true;
        }catch(Exception ex){return false;}
    }
    static void clearState(SharedPreferences.Editor edit,int slot){
        edit.remove("due"+slot).remove("sample"+slot).remove("day"+slot);
    }
    static boolean record(RuleFile rule,int slot,SharedPreferences db,SharedPreferences.Editor edit,
                          long now,RuleSignal signal,boolean initialize){
        if(rule.when<RuleFile.CLOCK)return !initialize;
        if(rule.when==RuleFile.CLOCK){
            long day=RuleSignal.day(now,java.time.ZoneId.systemDefault(),rule.parameter);
            String key="day"+slot;
            long previous=initialize?day:db.getLong(key,day);
            edit.putLong(key,Math.max(previous,day));
            return day>previous;
        }
        String key="sample"+slot;
        Boolean active=signal.active(rule);
        if(active==null){edit.remove(key);return false;}
        boolean entered=!initialize&&active&&!db.getBoolean(key,true);
        edit.putBoolean(key,active);
        return entered;
    }
    // A slot saved as both a draft and an enabled rule by an older version
    // stays off until the user explicitly saves the draft.
    private static int scheduledCode(SharedPreferences db,int slot){
        return db.contains("draft"+slot)?0:db.getInt("rule"+slot,0);
    }
    public static void recover(Context c){
        SharedPreferences prefs=c.getSharedPreferences("atlas.rules",0);
        Set<Integer> scheduled=new HashSet<>();
        for(JobInfo j:c.getSystemService(JobScheduler.class).getAllPendingJobs())scheduled.add(j.getId());
        for(int i=0;i<Sequences.MAX;i++){
            if(!prefs.contains("rule"+i)&&!scheduled.contains(RulesPage.BASE+i))continue;
            int code=scheduledCode(prefs,i);
            JobScheduler scheduler=c.getSystemService(JobScheduler.class);
            JobInfo existing=scheduler.getPendingJob(RulesPage.BASE+i);
            if(!RuleFile.validCode(code)||code/10000%100==0||BackgroundPage.paused(c,0)){if(existing!=null)scheduler.cancel(RulesPage.BASE+i);continue;}
            if(existing==null||!existing.isPersisted()||existing.getIntervalMillis()!=RulesPage.MINUTES[code/10000%100]*60000L||!prefs.contains("due"+i))
                schedule(c,i,code);
        }
    }
    @Override public boolean onStartJob(JobParameters params){
        int slot=params.getJobId()-RulesPage.BASE;
        int value=scheduledCode(getSharedPreferences("atlas.rules",0),slot);
        if(!RuleFile.validCode(value)||value/10000%100==0||BackgroundPage.paused(this,0))return false;
        FutureTask<Void> f=new FutureTask<Void>(()->{
            SharedPreferences db=getSharedPreferences("atlas.rules",0);
            if(value!=scheduledCode(db,slot)||BackgroundPage.paused(this,0))return null;
            RuleFile rule=new RuleFile(value,db.getInt("else"+slot,0));
            RuleSignal signal=RuleSignal.read(this,rule.bluetooth());
            long now=System.currentTimeMillis(),due=db.getLong("due"+slot,0);
            SharedPreferences.Editor edit=db.edit().putLong("due"+slot,now+RulesPage.MINUTES[rule.when]*60000L);
            boolean fire=record(rule,slot,db,edit,now,signal,false);
            if(Thread.currentThread().isInterrupted()||value!=scheduledCode(db,slot)||BackgroundPage.paused(this,0))return null;
            edit.apply();
            if(fire)evaluate(this,slot,rule.condition,rule.task,rule.alternate,signal,
                rule.when>=RuleFile.CLOCK?RuleFile.trigger(rule.when,rule.parameter):
                due==0?"Срок неизвестен":"Задержка относительно плана · "+Math.max(0,now-due)/1000+" с");
            else if(rule.when>RuleFile.CLOCK&&signal.active(rule)==null)
                log(this,slot,RuleFile.trigger(rule.when,rule.parameter),"Нет данных для проверки. Проверьте доступ к устройству.");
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
        if(key.matches("theme|accent|font|motion|columns|order"))return true;
        if(!key.matches("(?:pin|hide|folder|color)\\.[A-Z_]+"))return false;
        try{Section.valueOf(key.substring(key.indexOf('.')+1));return true;}
        catch(IllegalArgumentException unknown){return false;}
    }
    static void restore(Context c)throws Exception{
        JSONObject obj=new JSONObject(c.getSharedPreferences("atlas.rules",0).getString("desktop",""));
        SharedPreferences home=c.getSharedPreferences(SettingsTransfer.HOME,0);
        if(LayoutProfiles.locked(home))throw new IOException("Сначала разблокируйте раскладку на главном экране");
        JSONObject effective=new JSONObject(LayoutProfiles.snapshot(home,true));
        SharedPreferences.Editor e=home.edit();
        Iterator<String> keys=obj.keys();
        while(keys.hasNext()){
            String key=keys.next();if(!allowed(key))continue;
            Object v=obj.get(key);
            if(v==JSONObject.NULL){effective.remove(key);e.remove(key);continue;}
            if(!SettingsTransfer.valid(key,v,true))throw new IOException("Повреждена копия рабочего стола");
            effective.put(key,v);
            if(v instanceof Integer)e.putInt(key,(Integer)v);
            else if(v instanceof Boolean)e.putBoolean(key,(Boolean)v);
            else if(v instanceof String)e.putString(key,(String)v);
        }
        if(!SettingsTransfer.hasVisibleSection(effective))throw new IOException("В копии скрыты все разделы");
        e.remove("layout.undo").apply();
    }
    static String perform(Context c,int condition,int task)throws Exception{
        return perform(c,condition,task,0);
    }
    static String perform(Context c,int condition,int task,int otherwise)throws Exception{
        return perform(c,condition,task,otherwise,RuleSignal.read(c,condition>=5&&condition<=7));
    }
    private static String perform(Context c,int condition,int task,int otherwise,RuleSignal signal)throws Exception{
        int battery=signal.battery;boolean wifi=signal.wifi;
        Boolean matches=signal.condition(condition);
        if(matches==null)return condition==3?"Пропуск • уровень заряда неизвестен.":
            "Пропуск • Bluetooth недоступен. Проверьте разрешение.";
        if(!matches){
            if(otherwise<1||otherwise>3)return "Пропуск • условие не выполнено";
            return "Иначе · "+perform(c,0,otherwise-1,0,signal);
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
            for(Section s:Section.values())for(String prefix:new String[]{"hide.","pin.","folder.","color."})
                out.put(prefix+s.name(),JSONObject.NULL);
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
        return evaluate(c,n,cond,op,otherwise,RuleSignal.read(c,cond>=5&&cond<=7),"Вручную");
    }
    private static synchronized String evaluate(Context c,int n,int cond,int op,int otherwise,RuleSignal signal,String timing){
        String result;
        SharedPreferences db=c.getSharedPreferences("atlas.rules",0);
        String tail=Boolean.TRUE.equals(signal.condition(cond))?db.getString("tail"+n,""):"";
        boolean resume=db.getBoolean("resume"+n,false);
        StringBuilder trace=new StringBuilder();
        for(int i=0;i<=tail.length();i++){
            if(Thread.currentThread().isInterrupted())break;
            boolean failed=false;
            try{
                result=i==0?perform(c,cond,op,otherwise,signal):perform(c,0,tail.charAt(i-1)-48,0,signal);
                failed=result.matches(".*ошибок [1-9][0-9]*");
            }catch(Exception ex){result="Ошибка • "+ex.getClass().getSimpleName();failed=true;}
            if(!tail.isEmpty())trace.append(i+1).append(". ");
            trace.append(result).append("\n");
            if(failed&&!resume)break;
        }
        result=trace.toString().trim();
        return log(c,n,timing,result);
    }
    private static synchronized String log(Context c,int n,String timing,String result){
        SharedPreferences db=c.getSharedPreferences("atlas.rules",0);
        String log=java.text.DateFormat.getDateTimeInstance().format(new Date())+" · "+Sequences.name(db,n)+" · "+timing+"\n"+result+"\n\n"+db.getString("log","");
        db.edit().putString("log",log.substring(0,Math.min(6000,log.length()))).apply();return result;
    }
}
