package ru.atlas.one;

import android.app.Activity;
import android.content.Context;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.os.SystemClock;
import java.util.*;

/** Passive channel occupancy estimate from Android's own cache. No identifiers persisted. */
final class ChannelSurvey {
    static int width(int code){
        switch(code){case 1:return 40;case 2:case 4:return 80;case 3:return 160;case 5:return 320;default:return 20;}
    }
    static boolean overlaps(int a,int wa,int b,int wb){
        return a>0&&b>0&&2*Math.abs(a-b)<wa+wb;
    }
    static int center(ScanResult r){
        return r.centerFreq0>0&&width(r.channelWidth)>20?r.centerFreq0:r.frequency;
    }
    static String report(List<ScanResult> scans,int mhz,long now){
        List<ScanResult> recent=new ArrayList<>();
        long age=0,nearest=Long.MAX_VALUE;
        TreeSet<Integer> widths=new TreeSet<>();
        for(ScanResult r:scans){
            long delta=now-r.timestamp/1000;
            if(r.timestamp<=0||delta<0||r.frequency<2400||r.frequency>7125)continue;
            nearest=Math.min(nearest,delta);
            if(delta>120000)continue;
            widths.add(width(r.channelWidth));
            recent.add(r);age=Math.max(age,delta);
        }
        if(recent.isEmpty())return "Нет свежих данных. "+(nearest==Long.MAX_VALUE?"":"Последний замер • "+nearest/1000+" с назад. ")+"Откройте системный список Wi-Fi и повторите замер.";
        TreeMap<Integer,Integer> bins=new TreeMap<>();
        int count=0;
        for(ScanResult r:recent){
            bins.put(r.frequency,bins.getOrDefault(r.frequency,0)+1);
            if(overlaps(mhz,20,center(r),width(r.channelWidth))||
                (r.channelWidth==4&&overlaps(mhz,20,r.centerFreq1,80)))count++;
        }
        StringBuilder out=new StringBuilder("Перекрытие полосы 20 МГц у ").append(mhz).append(" МГц · ").append(count)
            .append(" из ").append(recent.size()).append(" точек, включая свою, если она видна. Данные до ").append((age+999)/1000)
            .append(" с назад. Это оценка по частотам, без измерения времени занятости эфира.");
        out.append("\nШирина полос • ").append(widths).append(" МГц");
        for(Map.Entry<Integer,Integer> entry:bins.entrySet())out.append("\n").append(entry.getKey()).append(" МГц  ·  ").append(entry.getValue());
        return out.toString();
    }
    static String read(Activity a,int mhz){
        try{
            if(a.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)!=0)return "Для списка каналов разрешите точное местоположение в настройках Wi-Fi приложения.";
            WifiManager wifi=(WifiManager)a.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if(wifi!=null&&mhz>0)return report(wifi.getScanResults(),mhz,SystemClock.elapsedRealtime());
        }catch(RuntimeException unavailable){/* Permission, location or system scan limits. */}
        return "Каналы недоступны. Проверьте Wi-Fi, геолокацию и разрешения.";
    }
}
