package ru.atlas.one;
import android.app.*;
import android.content.*;
import android.os.*;
import java.util.*;
import java.time.*;

/** No effects during forecast. A scheduled approval never executes in the background. */
final class ScheduleTools {
    static String overlapping(SharedPreferences p,int slot,RuleFile r){
        if(r.when!=RuleFile.CLOCK)return "";
        StringBuilder b=new StringBuilder();
        for(int i=0;i<Sequences.MAX;i++)if(i!=slot&&p.contains("rule"+i)&&!p.contains("draft"+i)){
            try{
                RuleFile other=RuleFile.load(p,i);
                if(other.when==r.when&&other.parameter==r.parameter)
                    b.append("«").append(r.name).append("» и «").append(other.name).append("» · одинаковое время\n");
            }catch(Exception ignored){}
        }
        return b.toString();
    }
    static String week(SharedPreferences db,LocalDate start,RuleSignal before,RuleSignal sample,ZoneId zone){
        StringBuilder out=new StringBuilder("Модель на 7 дней · одинаковое тестовое событие каждый день. Учитываются только сохранённые включённые правила. Действия не выполняются.\n");
        for(int d=0;d<7;d++){
            LocalDate day=start.plusDays(d);out.append("\n").append(day).append('\n');Map<Integer,String> clock=new HashMap<>();
            for(int i=0;i<Sequences.MAX;i++){
                if(!db.contains("rule"+i)||db.contains("draft"+i)||db.getStringSet("exclude."+i,Collections.emptySet()).contains(day.toString()))continue;
                try{
                    RuleFile r=RuleFile.load(db,i);
                    if(r.when==0)continue;
                    if(r.when>RuleFile.CLOCK&&!(Boolean.FALSE.equals(before.active(r))&&Boolean.TRUE.equals(sample.active(r))))continue;
                    Boolean ok=r.matches(sample);if(ok==null||!ok&&r.alternate==0)continue;
                    String when=RuleFile.trigger(r.when,r.parameter);
                    if(r.when==RuleFile.CLOCK){
                        LocalDateTime local=day.atTime(r.parameter/60,r.parameter%60);
                        ZonedDateTime moment=local.atZone(zone);
                        when=moment.toLocalTime().toString();
                        if(zone.getRules().getValidOffsets(local).size()!=1)when+=" · переход времени";
                        String conflict=clock.put(moment.getHour()*60+moment.getMinute(),r.name);
                        if(conflict!=null)out.append("Совпадение с «").append(conflict).append("» · ");
                    }else if(r.when<RuleFile.CLOCK)when+=" · до "+(1440/RulesPage.MINUTES[r.when])+" раз";
                    out.append(when).append(" · ").append(r.name).append(" → ").append(ok?r.first():RulesPage.ELSE[r.alternate]).append('\n');
                }catch(Exception bad){out.append("Не удалось прочесть правило №").append(i+1).append('\n');}
            }
        }
        return out.toString();
    }
    static boolean notify(Context c,int id,String title,String text,Intent intent){
        try{
            NotificationManager manager=c.getSystemService(NotificationManager.class);
            if(!manager.areNotificationsEnabled())return false;
            String channel="atlas_rule_review";
            manager.createNotificationChannel(new NotificationChannel(channel,"Сценарии и место",NotificationManager.IMPORTANCE_DEFAULT));
            if(manager.getNotificationChannel(channel).getImportance()==0)return false;
            PendingIntent tap=PendingIntent.getActivity(c,id,intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            Notification.Builder b=new Notification.Builder(c,channel).setSmallIcon(R.drawable.atlas_files).setContentTitle(title)
                .setContentText(text).setContentIntent(tap).setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true);
            if(intent.hasExtra("approve"))b.setTimeoutAfter(300000);
            manager.notify(id,b.build());return true;
        }catch(RuntimeException e){return false;}
    }
    static boolean request(Context c,SharedPreferences p,int slot,RuleFile r){
        try{
            String nonce=UUID.randomUUID().toString();
            p.edit().putLong("expiry."+slot,SystemClock.elapsedRealtime()+300000).putString("review."+slot,r.json()).putString("nonce."+slot,nonce).apply();
            return notify(c,91100+slot,"Подтвердите сценарий за 5 минут",r.name+" · "+r.first(),
                new Intent(c,RulesPage.class).putExtra("approve",slot).putExtra("nonce",nonce));
        }catch(Exception e){return false;}
    }
    static synchronized boolean valid(SharedPreferences p,int slot,String nonce,boolean consume){
        if(slot<0||slot>=Sequences.MAX||nonce==null||!nonce.equals(p.getString("nonce."+slot,null)))return false;
        long rest=p.getLong("expiry."+slot,0)-SystemClock.elapsedRealtime();
        if(consume)p.edit().remove("nonce."+slot).remove("expiry."+slot).apply();
        try{return rest>0&&rest<=300000&&p.contains("rule"+slot)&&!p.contains("draft"+slot)&&p.getBoolean("ask."+slot,false)
            &&!RuleArchive.excluded(p,slot,System.currentTimeMillis())&&RuleFile.load(p,slot).same(RuleFile.read(p.getString("review."+slot,"")));}
        catch(Exception invalid){return false;}
    }
}
