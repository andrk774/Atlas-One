package ru.torrent;

import ru.atlas.one.Limits;

import java.util.Locale;

final class Rules {
    static String block(boolean wifiOnly,boolean wifi,int threshold,int level,boolean powered){
        if(wifiOnly&&!wifi)return "Ожидание Wi-Fi";
        if(!powered&&threshold>0&&level>=0&&level<=threshold)return "Пауза до зарядки";
        return "";
    }
    static boolean window(int start,int end,int hour){
        if(start==end)return true;
        return start<end?hour>=start&&hour<end:hour>=start||hour<end;
    }
    // Bit zero is Monday. After midnight the previous day's overnight window still applies.
    static boolean schedule(int mask,int from,int until,int day,int minute){
        if(from>until&&minute<until)day=(day+6)%7;
        return (mask&(1<<day))!=0&&window(from,until,minute);
    }
    static String time(int minutes){return String.format(Locale.ROOT,"%02d:%02d",minutes/60,minutes%60);}
    static int minute(String value)throws java.io.IOException{
        if(!value.matches("([01]?[0-9]|2[0-3]):[0-5][0-9]"))
            throw new java.io.IOException("Введите время в формате ЧЧ:ММ");
        int sep=value.indexOf(':');
        return Integer.parseInt(value.substring(0,sep))*60+Integer.parseInt(value.substring(sep+1));
    }
    static boolean matches(String title,String include,String exclude){
        String lower=title.toLowerCase(Locale.ROOT);
        if(include.trim().length()<2||!lower.contains(include.trim().toLowerCase(Locale.ROOT)))return false;
        for(String skipped:exclude.toLowerCase(Locale.ROOT).split(",")){
            String word=skipped.trim();
            if(!word.isEmpty()&&lower.contains(word))return false;
        }
        return true;
    }
    static int bytes(int kib){
        return Math.max(0,Math.min(Limits.DOWN.max,kib))*1024;
    }
    static boolean slot(int active,int limit){return active<Math.max(1,Math.min(Limits.PARALLEL.max,limit));}
    static long average(long old,long next){return next<=0?0:old<=0?next:(old*3+next)/4;}
    static String eta(long remaining,long rate){
        if(remaining<=0||rate<=0)return "—";
        long s=1+(remaining-1)/rate;
        if(s<60)return s+" с";
        if(s<3600)return s/60+" мин";
        return String.format(Locale.ROOT,"%d ч %02d мин",s/3600,(s/60)%60);
    }
}
