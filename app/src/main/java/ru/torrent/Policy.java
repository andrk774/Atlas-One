package ru.torrent;

import ru.atlas.one.Limits;

import android.content.*;
import android.net.*;
import android.os.*;
import java.io.*;

final class Policy {
    final SharedPreferences prefs;
    private final Context context;
    Policy(Context c){context=c.getApplicationContext();prefs=Limits.store(context);}
    int parallel(){return Limits.PARALLEL.read(prefs);}
    int down(){return Rules.bytes(Limits.DOWN.read(prefs));}
    int up(){return Rules.bytes(Limits.UP.read(prefs));}
    int battery(){return prefs.getInt("battery",15);}
    boolean wifi(){return prefs.getBoolean("wifi",false)||MobileBudget.exhausted(prefs);}
    boolean mobile(){
        ConnectivityManager cm=context.getSystemService(ConnectivityManager.class);
        NetworkCapabilities caps=cm.getNetworkCapabilities(cm.getActiveNetwork());
        return caps!=null&&(caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)&&!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
            &&!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED));
    }
    String tree(){return prefs.getString("tree","");}
    boolean auto(){return !ru.atlas.one.BackgroundPage.paused(context,3)&&prefs.getBoolean("auto",false);}
    int from(){return prefs.getInt("startMinute",prefs.getInt("from",0)*60);}
    int until(){return prefs.getInt("endMinute",prefs.getInt("until",0)*60);}
    int days(){return prefs.getInt("days",127);}
    long maxBytes(){return Limits.SIZE.bytes(prefs);}
    long rssCap(){return cap(Limits.RSS_SIZE.bytes(prefs));}
    long capFor(Jobs.Item item){return item.fromFeed?rssCap():cap(item.cap);}
    long cap(long specific){
        long all=maxBytes();return specific<=0?all:all<=0?specific:Math.min(all,specific);
    }
    boolean scheduled(java.util.Calendar now){
        int day=(now.get(java.util.Calendar.DAY_OF_WEEK)+5)%7;
        int minute=now.get(java.util.Calendar.HOUR_OF_DAY)*60+now.get(java.util.Calendar.MINUTE);
        return Rules.schedule(days(),from(),until(),day,minute);
    }
    String summary(){
        if(!auto())return "Автоматизация выключена";
        String why=blocked();
        return (from()==until()?"Весь день":Rules.time(from())+" – "+Rules.time(until()))+
            "   ·   "+(why.isEmpty()?"Условия выполнены":why)+(prefs.getBoolean("rss",false)?"   ·   RSS":"");
    }
    void clearQueue(){
        SharedPreferences.Editor e=prefs.edit();
        for(String key:prefs.getAll().keySet())if(key.startsWith("run."))e.remove(key);
        e.apply();
    }
    boolean waiting(String id){return auto()&&prefs.getBoolean("run."+id,false);}
    void enqueue(String id,boolean enabled){
        if(enabled&&auto())prefs.edit().putBoolean("run."+id,true).apply();
        else prefs.edit().remove("run."+id).apply();
    }
    boolean charging(){
        BatteryManager b=context.getSystemService(BatteryManager.class);
        return b!=null&&b.isCharging();
    }
    String blocked(){
        if(auto()){
            if(!scheduled(java.util.Calendar.getInstance()))return "Вне расписания • ближайшее окно "+Rules.time(from())+" – "+Rules.time(until())+" в выбранные дни";
            if(prefs.getBoolean("plug",false)&&!charging())return "Ожидание зарядки";
        }
        boolean onWifi=false;
        if(wifi()){
            ConnectivityManager cm=context.getSystemService(ConnectivityManager.class);
            NetworkCapabilities caps=cm.getNetworkCapabilities(cm.getActiveNetwork());
            onWifi=caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&!caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
        }
        if(!onWifi&&MobileBudget.exhausted(prefs))return "Месячный бюджет исчерпан · подключитесь к Wi-Fi";
        BatteryManager b=context.getSystemService(BatteryManager.class);
        return Rules.block(wifi(),onWifi,battery(),b==null?-1:b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY),b!=null&&b.isCharging());
    }
    void allow()throws IOException{String why=blocked();if(!why.isEmpty())throw new IOException(why);}
    okhttp3.OkHttpClient feedClient()throws IOException{
        okhttp3.OkHttpClient.Builder client=Sources.http();
        if(wifi()){
            ConnectivityManager cm=context.getSystemService(ConnectivityManager.class);
            Network net=cm.getActiveNetwork();
            NetworkCapabilities caps=cm.getNetworkCapabilities(net);
            if(caps==null||!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))
                throw new IOException("Ожидание Wi-Fi");
            client.socketFactory(net.getSocketFactory()).dns(host->java.util.Arrays.asList(net.getAllByName(host)));
        }
        return client.build();
    }
    org.libtorrent4j.SettingsPack config()throws IOException{
        allow();
        org.libtorrent4j.SettingsPack cfg=Engine.defaults().downloadRateLimit(down()).uploadRateLimit(up());
        if(wifi()){
            ConnectivityManager cm=context.getSystemService(ConnectivityManager.class);
            Network network=cm.getActiveNetwork();
            NetworkCapabilities caps=cm.getNetworkCapabilities(network);
            LinkProperties lp=cm.getLinkProperties(network);
            StringBuilder ips=new StringBuilder(),listen=new StringBuilder();
            if(lp!=null&&caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&!caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)){
                for(LinkAddress a:lp.getLinkAddresses()){
                    java.net.InetAddress ip=a.getAddress();
                    if(ip.isLinkLocalAddress()||ip.isLoopbackAddress()||ip.isAnyLocalAddress())continue;
                    String address=ip.getHostAddress();
                    if(ips.length()>0){ips.append(",");listen.append(",");}
                    ips.append(address);listen.append(ip instanceof java.net.Inet6Address?"["+address+"]":address).append(":0");
                }
            }
            if(ips.length()==0)throw new IOException("Нет адреса Wi-Fi");
            cfg.setString(org.libtorrent4j.swig.settings_pack.string_types.outgoing_interfaces.swigValue(),ips.toString());
            cfg.listenInterfaces(listen.toString());
        }
        return cfg;
    }
}
