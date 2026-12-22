package ru.atlas.one;

import android.app.*;
import android.content.*;
import android.net.*;
import android.os.*;
import org.json.*;
import java.util.*;

/** Opt-in recent Wi-Fi connections seen by the foreground app. No system history or credentials. */
public final class WifiJournal implements Application.ActivityLifecycleCallbacks {
    private static final int MAX=30;
    private final Application app;
    private final SharedPreferences prefs;
    private int started;
    private ConnectivityManager.NetworkCallback listener;
    private Network last;
    private boolean sessionStart=true;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Runnable stop=()->{if(started==0)unregister();};
    private static WifiJournal shared;
    private WifiJournal(Application application){
        app=application;prefs=app.getSharedPreferences("atlas.wifi.history",Context.MODE_PRIVATE);
    }
    public static void attach(Application application){
        shared=new WifiJournal(application);
        application.registerActivityLifecycleCallbacks(shared);
    }
    static WifiJournal get(Application app){
        if(shared==null||shared.app!=app)attach(app);
        return shared;
    }
    boolean enabled(){return prefs.getBoolean("enabled",false);}
    boolean enable(boolean value){
        prefs.edit().putBoolean("enabled",value).apply();
        if(value&&started>0)register();else unregister();
        return enabled();
    }
    void clear(){sessionStart=true;prefs.edit().remove("items").apply();}
    void retention(int days){
        if(days!=0&&days!=1&&days!=7&&days!=30)throw new IllegalArgumentException();
        prefs.edit().putInt("days",days).apply();
        entries();
    }
    static JSONArray keep(JSONArray source,long since){
        JSONArray result=new JSONArray();
        for(int i=0;i<source.length();i++){
            JSONObject row=source.optJSONObject(i);
            if(row!=null&&row.optLong("at",-1)>=since)result.put(row);
        }
        return result;
    }
    JSONArray entries(){
        int days=prefs.getInt("days",0);
        JSONArray all=raw();
        if(days==0)return all;
        JSONArray filtered=keep(all,System.currentTimeMillis()-days*86400000L);
        if(filtered.length()!=all.length())prefs.edit().putString("items",filtered.toString()).apply();
        return filtered;
    }
    private JSONArray raw(){
        try{return new JSONArray(prefs.getString("items","[]"));}catch(JSONException bad){return new JSONArray();}
    }
    void remember(String name,String band,long time){
        record(name,band,time,false);
    }
    void record(String name,String band,long time,boolean lost){
        if(!enabled())return;
        String label=WifiState.safeName(name);
        JSONArray old=entries(),updated=new JSONArray();
        try{
            if(old.length()>0){
                JSONObject recent=old.getJSONObject(0);
                long delta=time-recent.getLong("at");
                if(!sessionStart&&!lost&&recent.optBoolean("lost")&&delta>=0)recent.put("duration",delta);
                if(!sessionStart&&lost==recent.optBoolean("lost")&&delta>=0&&delta<60000&&label.equals(recent.getString("name"))&&band.equals(recent.getString("band")))return;
            }
            JSONObject entry=new JSONObject().put("at",time).put("name",label).put("band",band);
            if(sessionStart&&old.length()>0)entry.put("gap",true);
            sessionStart=false;
            if(lost)entry.put("lost",true);
            updated.put(entry);
            for(int i=0;i<old.length()&&updated.length()<MAX;i++)updated.put(old.get(i));
            prefs.edit().putString("items",updated.toString()).apply();
        }catch(JSONException ignored){}
    }
    static String summary(JSONArray items,long since){
        int count=0,unknown=0,gaps=0;long duration=0;
        JSONObject after=null;
        for(int i=0;i<items.length();i++){
            JSONObject row=items.optJSONObject(i);if(row==null)continue;
            long at=row.optLong("at",-1);
            if(at<since)continue;
            boolean same=after!=null&&!after.optBoolean("gap");
            if(after!=null&&!same)gaps++;
            if(row.optBoolean("lost")){
                count++;
                if(same&&!after.optBoolean("lost")&&row.optLong("duration",-1)>=0&&after.optLong("at")-at==row.optLong("duration"))duration+=row.optLong("duration");
                else unknown++;
            }
            after=row;
        }
        return "Обрывов · "+count+"   /   подтверждено "+duration/1000+" с\nБез данных о длительности · "+unknown+
            "\nПромежутков без наблюдения · "+gaps;
    }
    private void register(){
        if(listener!=null||!enabled())return;
        sessionStart=true;
        ConnectivityManager cm=app.getSystemService(ConnectivityManager.class);
        listener=new ConnectivityManager.NetworkCallback(){
            @Override public void onCapabilitiesChanged(Network network,NetworkCapabilities caps){
                if(listener!=this||started==0||!enabled())return;
                if(!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)){
                    if(network.equals(last))record("","",System.currentTimeMillis(),true);
                    last=null;return;
                }
                if(network.equals(last))return;
                WifiState s=WifiState.read(app);
                if(!s.wifi||s.vpn||s.mobile||!s.active)return;
                last=network;remember(s.ssid,s.band(),System.currentTimeMillis());
            }
            @Override public void onLost(Network network){if(listener==this&&network.equals(last)){
                last=null;record("","",System.currentTimeMillis(),true);
            }}
        };
        try{cm.registerDefaultNetworkCallback(listener,handler);}
        catch(RuntimeException failure){listener=null;prefs.edit().putBoolean("enabled",false).apply();}
    }
    private void unregister(){
        ConnectivityManager.NetworkCallback old=listener;
        listener=null;last=null;
        if(old!=null)try{app.getSystemService(ConnectivityManager.class).unregisterNetworkCallback(old);}
        catch(RuntimeException ignored){}
    }
    @Override public void onActivityStarted(Activity a){
        handler.removeCallbacks(stop);if(++started==1)register();
    }
    @Override public void onActivityStopped(Activity a){
        if(started>0&&--started==0)handler.postDelayed(stop,400);
    }
    @Override public void onActivityCreated(Activity a,Bundle b){}
    @Override public void onActivityDestroyed(Activity a){}
    @Override public void onActivityPaused(Activity a){}
    @Override public void onActivityResumed(Activity a){}
    @Override public void onActivitySaveInstanceState(Activity a,Bundle b){}
}
