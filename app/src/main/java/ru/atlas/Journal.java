package ru.atlas;
import android.content.SharedPreferences;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import org.json.*;
import java.util.*;
public final class Journal extends NotificationListenerService {
    @Override public void onNotificationPosted(StatusBarNotification item){
        SharedPreferences p=getSharedPreferences("settings",0);
        if(!p.getBoolean("journalAlerts",false)||item==null)return;
        String pkg=item.getPackageName();
        if(pkg!=null&&pkg.matches("ru\\.(volna|kadr|reader|fraza|most|marshrut|reliz|paket|nositel)"))log(p,"Уведомление • "+pkg);
    }
    static synchronized void clear(SharedPreferences p){p.edit().remove("changes").remove("journal").apply();}
    static synchronized void log(SharedPreferences p,String event){update(p,event);}
    static synchronized String report(SharedPreferences p){return update(p,null);}
    static String update(SharedPreferences p,String event){
        long now=System.currentTimeMillis(),limit=now-p.getInt("journalDays",1)*86400000L;
        JSONArray old;
        try{old=new JSONArray(p.getString("journal","[]"));}catch(JSONException e){old=new JSONArray();}
        JSONArray kept=new JSONArray();StringBuilder out=new StringBuilder();
        if(event!=null)kept.put(new JSONArray().put(now).put(event.replace('\n',' ')));
        for(int i=0;i<old.length()&&kept.length()<200;i++){
            JSONArray entry=old.optJSONArray(i);
            if(entry!=null&&entry.optLong(0)>=limit)kept.put(entry);
        }
        p.edit().putString("journal",kept.toString()).apply();
        if(event!=null)return "";
        for(int i=0;i<kept.length();i++){
            JSONArray row=kept.optJSONArray(i);
            out.append(new Date(row.optLong(0))).append(" • ").append(row.optString(1)).append('\n');
        }
        if(p.contains("changes"))out.append("Старый журнал до обновления\n").append(p.getString("changes",""));
        return out.length()==0?"Пока нет событий":out.toString();
    }
}
