package ru.atlas.one;
import android.content.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

final class Sequences {
    // Leave JobScheduler slots for the other components on API 26.
    static final int MAX=48;
    static final String KEY="(?:rule|draft|else|name|tail|resume)(?:[0-9]|[1-3][0-9]|4[0-7])";
    static String name(SharedPreferences db,int index){
        return db.getString("name"+index,"Сценарий "+(index+1));
    }
    static boolean valid(String key,Object v){
        if(!key.matches(KEY))return false;
        if(key.startsWith("name"))return v instanceof String&&((String)v).matches("[^\\p{Cntrl}]{1,48}");
        if(key.startsWith("tail"))return v instanceof String&&((String)v).matches("[012]{0,11}");
        if(key.startsWith("resume"))return v instanceof Boolean;
        return v instanceof Integer&&(key.startsWith("else")?(Integer)v>=0&&(Integer)v<=3:RuleFile.validCode((Integer)v));
    }
    static String describe(String tail){
        StringBuilder b=new StringBuilder();
        for(int i=0;i<tail.length();i++)b.append("\n").append(i+2).append(". ").append(RulesPage.THEN[tail.charAt(i)-48]);
        return b.toString();
    }
    static String next(RuleFile r,ZonedDateTime now,long due){
        if(r.when==0)return "Вручную • расписания нет";
        if(r.when>RuleFile.CLOCK)return "По событию • время заранее неизвестно. Проверка примерно раз в 15 минут.";
        long period=RulesPage.MINUTES[r.when]*60000L;
        long start=now.toInstant().toEpochMilli();
        ZonedDateTime tick=now.plusMinutes(RulesPage.MINUTES[r.when]);
        if(due>0){
            if(due<=start)due+=((start-due)/period+1)*period;
            tick=Instant.ofEpochMilli(due).atZone(now.getZone());
        }
        LocalDate day=now.toLocalDate();StringBuilder b=new StringBuilder(now.getZone().toString());
        for(int i=0;i<3;i++){
            if(r.when==RuleFile.CLOCK){
                do{tick=day.atTime(r.parameter/60,r.parameter%60).atZone(now.getZone());day=day.plusDays(1);}while(!tick.isAfter(now));
            }
            b.append("\n").append(tick.format(DateTimeFormatter.ofPattern("dd.MM.yyyy  HH:mm  XXX")));
            tick=tick.plusMinutes(RulesPage.MINUTES[r.when]);
        }
        return b+"\n\nОриентировочно. Android может задержать запуск.";
    }
    static String simulate(RuleFile rule,RuleSignal before,RuleSignal after,String tail){
        if(rule.when>RuleFile.CLOCK&&(!Boolean.FALSE.equals(before.active(rule))||!Boolean.TRUE.equals(after.active(rule))))
            return "Событие не совпало с «"+RuleFile.trigger(rule.when,rule.parameter)+"».";
        Boolean test=after.condition(rule.condition);
        if(test==null)return RulesPage.IF[rule.condition]+" • нет данных. Действия пропущены.";
        String branch=test?"Тогда · "+RulesPage.THEN[rule.task]+describe(tail):
            "Иначе · "+RulesPage.ELSE[rule.alternate];
        return RulesPage.IF[rule.condition]+" • "+(Boolean.TRUE.equals(test)?"да":"нет")+"\n"+branch;
    }
}
