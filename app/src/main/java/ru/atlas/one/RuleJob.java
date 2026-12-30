package ru.atlas.one;

import android.app.job.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

public final class RuleJob extends JobService {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Map<Integer,Future<?>> pending=new HashMap<>();
    static boolean schedule(Context c,int slot,int code){
        SharedPreferences.Editor edit=c.getSharedPreferences(SettingsTransfer.RULES,0).edit();
        if(!schedule(c,slot,code,edit))return false;
        edit.apply();return true;
    }
    // Save scheduling state and the rule in the same editor transaction.
    static boolean schedule(Context c,int slot,int code,SharedPreferences.Editor edit){
        try{return schedule(c,slot,code,edit,RuleFile.load(c.getSharedPreferences(SettingsTransfer.RULES,0),slot));}catch(IOException bad){return false;}
    }
    static boolean schedule(Context c,int slot,int code,SharedPreferences.Editor edit,RuleFile saved){
        if(BackgroundPage.paused(c,0))return false;
        if(!RuleFile.validCode(code))return false;
        int period=code/10000%100;
        if(period==0)return false;
        try{
            JobInfo.Builder b=new JobInfo.Builder(RulesPage.BASE+slot,new ComponentName(c,RuleJob.class));
            b.setPersisted(true);
            // A fallback or an alternative condition may need to run without power or Wi-Fi.
            if(saved.code==code&&!saved.any&&saved.alternate==0&&period<RuleFile.CLOCK){
                int condition=code/1000%10;
                if(condition==2||condition==4)b.setRequiresCharging(true);
                if(condition==1||condition==4)b.setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY);
            }
            b.setPeriodic(RulesPage.MINUTES[period]*60000L);
            SharedPreferences prefs=c.getSharedPreferences(SettingsTransfer.RULES,0);
            clearState(edit,slot);
            long now=System.currentTimeMillis();
            edit.putLong("due"+slot,now+RulesPage.MINUTES[period]*60000L);
            if(period>=RuleFile.CLOCK){
                RuleFile rule=new RuleFile(code,0);
                record(rule,slot,prefs,edit,now,RuleSignal.read(c,rule.bluetooth()),true);
            }
            return c.getSystemService(JobScheduler.class).schedule(b.build())==JobScheduler.RESULT_SUCCESS;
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
            RuleFile rule=RuleFile.load(db,slot);
            if(value!=rule.code)return null;
            RuleSignal signal=RuleSignal.read(this,rule.bluetooth());
            long now=System.currentTimeMillis(),due=db.getLong("due"+slot,0);
            SharedPreferences.Editor edit=db.edit().putLong("due"+slot,now+RulesPage.MINUTES[rule.when]*60000L);
            boolean fire=record(rule,slot,db,edit,now,signal,false);
            if(Thread.currentThread().isInterrupted()||value!=scheduledCode(db,slot)||!rule.same(RuleFile.load(db,slot))||BackgroundPage.paused(this,0))return null;
            edit.apply();
            if(fire&&RuleArchive.excluded(db,slot,now)){
                log(this,slot,"Календарь","Дата исключена из автозапуска");return null;
            }
            if(fire&&db.getBoolean("ask."+slot,false)){
                boolean requested=ScheduleTools.request(this,db,slot,rule);
                log(this,slot,"Подтверждение",requested?"Ожидание до 5 минут. Без подтверждения действия не выполняются.":"Уведомления недоступны. Действия пропущены.");
                return null;
            }
            if(fire)evaluate(this,slot,rule,signal,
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
        Future<?> previous=pending.put(slot,f);
        if(previous!=null)previous.cancel(true);
        worker.execute(f);return true;
    }
    private Executor getMainExecutorCompat(){return cmd->new Handler(Looper.getMainLooper()).post(cmd);}
    @Override public boolean onStopJob(JobParameters p){
        Future<?> f=pending.remove(p.getJobId()-RulesPage.BASE);if(f!=null)f.cancel(true);return false;
    }
    @Override public void onDestroy(){
        for(Future<?> f:pending.values())f.cancel(true);
        pending.clear();worker.shutdownNow();super.onDestroy();
    }
    static boolean allowed(String key){
        if(key.matches("theme|accent|accentSeed|font|motion|columns|order"))return true;
        if(!key.matches("(?:pin|hide|folder|color)\\.[A-Z_]+"))return false;
        try{Section.valueOf(key.substring(key.indexOf('.')+1));return true;}
        catch(IllegalArgumentException unknown){return false;}
    }
    static void restore(Context c)throws Exception{
        JSONObject obj=new JSONObject(LocalUsers.desktopSaves(c).getString("desktop",""));
        SharedPreferences home=LocalUsers.prefs(c,SettingsTransfer.HOME);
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
        LayoutProfiles.clear(e);e.apply();
    }
    // Retain the original single-operation entry points for local callers.
    static String perform(Context c,int condition,int task)throws Exception{
        return perform(c,condition,task,0);
    }
    static String perform(Context c,int condition,int task,int otherwise)throws Exception{
        RuleSignal signal=RuleSignal.read(c,condition>=5&&condition<=7);
        Boolean match=signal.condition(condition);
        if(match==null)return "Пропуск • нет данных";
        if(!match&&otherwise==0)return "Пропуск • условие не выполнено";
        return (match?"":"Иначе · ")+step(c,match?task:otherwise-1,0,signal).message;
    }
    static RuleResult snapshots(File base){
        int good=0,bad=0;
        try(DirectoryStream<Path> files=Files.newDirectoryStream(base.toPath(),"*.json")){
            for(Path item:files){
                if(Thread.currentThread().isInterrupted())return RuleResult.cancelled();
                String name=item.getFileName().toString();
                try(InputStream in=new FileInputStream(new File(base,name.substring(0,name.length()-5)))){
                    String sha=new JSONObject(new String(Files.readAllBytes(item),"UTF-8")).getString("sha");
                    if(sha.equals(DocumentsPage.digest(in,null)))good++;else bad++;
                }catch(InterruptedIOException cancelled){return RuleResult.cancelled();}
                catch(Exception unreadable){bad++;}
            }
        }catch(NoSuchFileException absent){
            // The app creates the directory only when saving its first snapshot.
            return RuleResult.skip("Снимков проверено 0 · снимков пока нет");
        }catch(IOException|DirectoryIteratorException|SecurityException unavailable){
            return RuleResult.error("Ошибка • не удалось прочитать папку снимков");
        }
        if(good+bad==0)return RuleResult.skip("Снимков проверено 0 · папка пуста");
        String text="Снимков проверено "+(good+bad)+" · ошибок "+bad;
        return bad==0?RuleResult.success(text):RuleResult.error(text);
    }
    static boolean visible(Context c,Section target){
        return !LocalUsers.prefs(c,SettingsTransfer.HOME).getBoolean("hide."+target.name(),false);
    }
    private static RuleResult step(Context c,int task,int section,RuleSignal signal)throws Exception{
        if(task==0)return RuleResult.success("Заряд "+(signal.battery<0?"—":signal.battery+"%")+" · Wi-Fi "+
            RuleSignal.label(signal.wifi)+" · свободно "+c.getFilesDir().getUsableSpace()/1048576+" МиБ");
        if(task==1)return snapshots(new File(c.getNoBackupFilesDir(),"snapshots"));
        if(task==2){
            JSONObject out=new JSONObject();
            SharedPreferences home,saved;
            synchronized(LocalUsers.class){
                home=LocalUsers.prefs(c,"atlas.one.launcher");
                saved=LocalUsers.desktopSaves(c);
            }
            Map<String,?> settings=home.getAll();
            for(String key:"theme accent accentSeed font motion columns order".split(" "))out.put(key,JSONObject.NULL);
            for(Section s:Section.values())for(String prefix:new String[]{"hide.","pin.","folder.","color."})
                out.put(prefix+s.name(),JSONObject.NULL);
            for(String key:settings.keySet())if(allowed(key))out.put(key,settings.get(key));
            if(!saved.edit().putString("desktop",out.toString()).commit())throw new IOException();
            return RuleResult.success("Сохранены настройки рабочего стола");
        }
        Section target=Section.values()[section];
        if(!visible(c,target))return RuleResult.skip("Пропуск • раздел «"+target.label+"» скрыт на рабочем столе");
        return new RuleResult(RuleResult.Status.SUCCESS,"Открыть раздел «"+target.label+"»",target);
    }
    static RuleResult execute(Context c,RuleFile rule,RuleSignal signal){
        if(Thread.currentThread().isInterrupted())return RuleResult.cancelled();
        Boolean test=rule.matches(signal);
        if(test==null)return RuleResult.skip("Пропуск • нет данных для проверки\n"+signal.inputs());
        if(!test&&rule.alternate==0)return RuleResult.skip("Пропуск • условие не выполнено");
        String steps=test?rule.task+rule.tail:String.valueOf(rule.alternate-1);
        long started=android.os.SystemClock.elapsedRealtime();
        StringBuilder trace=new StringBuilder(test?"":"Иначе · ");
        RuleResult.Status status=RuleResult.Status.SUCCESS;
        Section open=null;
        for(int i=0;i<steps.length();i++){
            RuleResult result;
            long began=android.os.SystemClock.elapsedRealtime();
            if(i>0&&rule.bluetooth()&&!RuleSignal.permission(c))
                return RuleResult.skip(trace+"Пропуск • доступ к Bluetooth отозван");
            try{
                result=Thread.currentThread().isInterrupted()?RuleResult.cancelled():
                    step(c,steps.charAt(i)-'0',rule.section,signal);
            }catch(InterruptedIOException|InterruptedException cancelled){
                result=RuleResult.cancelled();
            }catch(Exception ex){result=RuleResult.error("Ошибка • "+ex.getClass().getSimpleName());}
            if(steps.length()>1)trace.append(i+1).append(". ");
            trace.append(result.message);
            if(steps.length()>1)trace.append(" · ").append(android.os.SystemClock.elapsedRealtime()-began).append(" мс");
            trace.append("\n");
            if(result.open!=null)open=result.open;
            if(result.status==RuleResult.Status.CANCELLED){
                status=result.status;open=null;break;
            }
            if(result.status==RuleResult.Status.ERROR){
                status=result.status;
                if(!rule.resume)break;
            }else if(result.status==RuleResult.Status.SKIPPED&&status==RuleResult.Status.SUCCESS)status=result.status;
        }
        if(steps.length()>1)trace.append("Всего · ").append(android.os.SystemClock.elapsedRealtime()-started).append(" мс");
        return new RuleResult(status,trace.toString().trim(),open);
    }
    static String evaluate(Context c,int n,int cond,int op){
        return evaluate(c,n,cond,op,c.getSharedPreferences(SettingsTransfer.RULES,0).getInt("else"+n,0));
    }
    static String evaluate(Context c,int n,int cond,int op,int otherwise){
        try{
            RuleFile saved=RuleFile.load(c.getSharedPreferences(SettingsTransfer.RULES,0),n);
            RuleFile rule=new RuleFile(RuleFile.encode(0,0,cond,op,saved.section),otherwise,saved.name,
                saved.tail,saved.resume,saved.extra,saved.any);
            return evaluate(c,n,rule).message;
        }catch(IOException invalid){return invalid.getMessage();}
    }
    static RuleResult evaluate(Context c,int n,RuleFile rule){
        return evaluate(c,n,rule,RuleSignal.read(c,rule.bluetooth()),"Вручную");
    }
    private static synchronized RuleResult evaluate(Context c,int n,RuleFile rule,RuleSignal signal,String timing){
        RuleResult result=execute(c,rule,signal);
        log(c,n,timing,result.message);
        return result;
    }
    private static synchronized String log(Context c,int n,String timing,String result){
        SharedPreferences db=c.getSharedPreferences("atlas.rules",0);
        String label=db.getString("label."+n,"");
        if(!label.isEmpty())timing+=" · "+label;
        String log=java.text.DateFormat.getDateTimeInstance().format(new Date())+" · "+Sequences.name(db,n)+" · "+timing+"\n"+result+"\n\n"+db.getString("log","");
        db.edit().putString("log",log.substring(0,Math.min(6000,log.length()))).apply();return result;
    }
}
