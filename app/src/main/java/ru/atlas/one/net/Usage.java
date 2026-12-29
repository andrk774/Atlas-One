package ru.atlas.one.net;

import android.app.usage.NetworkStats;
import android.app.usage.NetworkStatsManager;
import android.content.*;
import android.content.pm.*;
import android.net.ConnectivityManager;
import java.util.*;

final class Usage {
    static final class Row {
        final int uid;
        long rx,tx,bg;
        String name,app;
        boolean state;
        Row(int id){uid=id;name="UID "+id;}
        long sum(){return rx+tx;}
        void add(long down,long up,int mode){
            rx+=down;tx+=up;
            if(mode==NetworkStats.Bucket.STATE_DEFAULT){state=true;bg+=down+up;}
            if(mode==NetworkStats.Bucket.STATE_FOREGROUND)state=true;
        }
    }
    final List<Row> rows=new ArrayList<>();
    String note="";
    @SuppressWarnings("deprecation")
    Usage(Context context){
        NetworkStatsManager service;
        try{service=context.getSystemService(NetworkStatsManager.class);}
        catch(RuntimeException denied){service=null;}
        if(service==null){note="Системная статистика недоступна";return;}
        long now=System.currentTimeMillis();
        Map<Integer,Row> byUid=new HashMap<>();
        for(int kind:new int[]{ConnectivityManager.TYPE_WIFI,ConnectivityManager.TYPE_MOBILE}){
            try(NetworkStats stats=service.querySummary(kind,null,now-86400000L,now)){
                NetworkStats.Bucket b=new NetworkStats.Bucket();
                while(stats.hasNextBucket()&&stats.getNextBucket(b)){
                    if(b.getUid()<0)continue;
                    Row r=byUid.computeIfAbsent(b.getUid(),Row::new);
                    r.add(b.getRxBytes(),b.getTxBytes(),b.getState());
                }
            }catch(Exception unavailable){note+=(kind==1?"Wi-Fi":"Мобильная сеть")+" · нет данных\n";}
        }
        PackageManager pm=context.getPackageManager();
        for(Row r:byUid.values()){
            if(r.sum()==0)continue;
            try{
                String[] names=pm.getPackagesForUid(r.uid);
                if(names!=null&&names.length>0){
                    Arrays.sort(names);if(names.length==1)r.app=names[0];
                    r.name=pm.getApplicationLabel(pm.getApplicationInfo(names[0],0))+
                        (names.length>1?" и ещё "+(names.length-1):"")+"\n"+String.join(", ",names);
                }
            }catch(Exception ignored){}
            rows.add(r);
        }
        rows.sort((x,y)->Long.compare(y.sum(),x.sum()));
    }
}
