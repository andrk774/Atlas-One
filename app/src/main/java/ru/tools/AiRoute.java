package ru.tools;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import java.net.*;
import java.io.IOException;
public final class AiRoute {
    public static final class Offline extends IOException{
        public Offline(){super("Для ИИ необходим активный VPN");}
    }
    public static boolean required(Context c){return c.getSharedPreferences("ai_route",0).getBoolean("only",false);}
    public static void set(Context c,boolean enabled){c.getSharedPreferences("ai_route",0).edit().putBoolean("only",enabled).apply();}
    public static Network vpn(Context c){
        ConnectivityManager cm=c.getSystemService(ConnectivityManager.class);
        if(cm==null)return null;
        Network network=cm.getActiveNetwork();
        NetworkCapabilities caps=network==null?null:cm.getNetworkCapabilities(network);
        return caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)?network:null;
    }
    public static HttpURLConnection open(Context c,URL url)throws IOException{
        HttpURLConnection conn;
        if(required(c)){
            Network n=vpn(c);
            if(n==null)throw new Offline();
            conn=(HttpURLConnection)n.openConnection(url);
        }else conn=(HttpURLConnection)url.openConnection();
        conn.setInstanceFollowRedirects(false);
        return conn;
    }
}
