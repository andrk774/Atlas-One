package ru.most;

import android.app.AlertDialog;
import android.net.nsd.*;
import android.os.*;
import android.widget.*;
import java.net.*;
import java.util.*;
import java.io.*;
import java.util.zip.*;

/** Only an ephemeral name and endpoint are advertised. Pairing remains out-of-band. */
@SuppressWarnings("deprecation")
final class Nearby {
    static final String TYPE="_atlasone._tcp.";
    final Main activity;
    final NsdManager nsd;
    final Handler ui=new Handler(Looper.getMainLooper());
    NsdManager.RegistrationListener published;
    NsdManager.DiscoveryListener search;
    AlertDialog dialog;
    int session;
    Nearby(Main owner){activity=owner;nsd=owner.getSystemService(NsdManager.class);}
    void stop(){
        session++;
        ui.removeCallbacksAndMessages(null);
        NsdManager.DiscoveryListener s=search;search=null;
        NsdManager.RegistrationListener r=published;published=null;
        if(s!=null)try{nsd.stopServiceDiscovery(s);}catch(RuntimeException ignored){}
        if(r!=null)try{nsd.unregisterService(r);}catch(RuntimeException ignored){}
        AlertDialog d=dialog;dialog=null;
        if(d!=null)d.dismiss();
    }
    void open(){
        if(published!=null){stop();activity.say("Видимость отключена");return;}
        if(nsd==null){activity.say("Обнаружение недоступно. Введите код вручную.");return;}
        if(activity.busy){activity.say("Дождитесь завершения операции");return;}
        if(activity.sending){
            activity.confirm("Показать адрес и порт отправителя другим устройствам в этой сети на 2 минуты? PIN и отпечаток сообщите лично.",this::share);
        }else find();
    }
    void share(){
        if(!activity.sending||activity.server==null||activity.server.isClosed())return;
        stop();
        int current=session;
        NsdServiceInfo endpoint=new NsdServiceInfo();
        endpoint.setServiceName("Atlas "+UUID.randomUUID().toString().substring(0,6));
        endpoint.setServiceType(TYPE);endpoint.setPort(activity.server.getLocalPort());
        published=new NsdManager.RegistrationListener(){
            public void onServiceRegistered(NsdServiceInfo info){ui.post(()->{
                if(session!=current)return;
                activity.say("Видимость включена · "+info.getServiceName()+" · 2 мин. Повторное нажатие отключит её.");

            });}
            public void onRegistrationFailed(NsdServiceInfo info,int error){ui.post(()->{if(session==current)error();});}
            public void onServiceUnregistered(NsdServiceInfo info){}
            public void onUnregistrationFailed(NsdServiceInfo info,int error){}
        };
        ui.postDelayed(()->{if(session==current)stop();},120000);
        try{nsd.registerService(endpoint,NsdManager.PROTOCOL_DNS_SD,published);}
        catch(RuntimeException unavailable){error();}
    }
    void error(){stop();activity.say("Поиск недоступен. Используйте ручной ввод кода.");}
    void find(){
        stop();
        int current=session;
        LinkedHashMap<String,NsdServiceInfo> nodes=new LinkedHashMap<>();
        ArrayAdapter<String> choices=new ArrayAdapter<>(ru.tools.Fields.light(activity),android.R.layout.simple_list_item_1);
        dialog=new ru.tools.FieldDialog(activity).setTitle("Отправители рядом · 30 с").setAdapter(choices,(d,i)->{
            NsdServiceInfo target=nodes.get(choices.getItem(i));
            stop();
            if(target!=null)resolve(target);
        }).setNegativeButton("Отмена",null).setNeutralButton("Ввести код",(d,i)->{stop();activity.joinPrompt();}).create();
        dialog.setOnDismissListener(d->{if(dialog==d)stop();});
        dialog.show();
        search=new NsdManager.DiscoveryListener(){
            public void onDiscoveryStarted(String type){}
            public void onDiscoveryStopped(String type){}
            public void onStartDiscoveryFailed(String type,int error){ui.post(()->{if(session==current)error();});}
            public void onStopDiscoveryFailed(String type,int error){}
            public void onServiceFound(NsdServiceInfo item){ui.post(()->{
                String key=item.getServiceName();
                if(session!=current||key==null||!key.matches("Atlas [0-9a-f]{6}([ (].*)?")||nodes.size()>=64)return;
                if(nodes.put(key,item)==null)choices.add(key);
            });}
            public void onServiceLost(NsdServiceInfo item){ui.post(()->{
                if(session==current&&nodes.remove(item.getServiceName())!=null)choices.remove(item.getServiceName());
            });}
        };
        try{nsd.discoverServices(TYPE,NsdManager.PROTOCOL_DNS_SD,search);}
        catch(RuntimeException unavailable){error();return;}
        ui.postDelayed(()->{if(current==session){stop();activity.say("Поиск завершён. На отправителе подготовьте ZIP и включите видимость.");}},30000);
    }
    void resolve(NsdServiceInfo target){
        int current=session;
        try{nsd.resolveService(target,new NsdManager.ResolveListener(){
            public void onResolveFailed(NsdServiceInfo info,int code){ui.post(()->{if(session==current)error();});}
            public void onServiceResolved(NsdServiceInfo info){ui.post(()->{
                if(session!=current)return;
                InetAddress host=info.getHost();
                if(!(host instanceof Inet4Address)||!host.isSiteLocalAddress()||info.getPort()<1||info.getPort()>65535){error();return;}
                activity.joinPrompt(host.getHostAddress()+":"+info.getPort());
            });}
        });}catch(RuntimeException no){error();}
    }
    static byte[] summary(File archive)throws IOException{
        StringBuilder names=new StringBuilder();
        int count=0,shown=0;long size=0;
        try(ZipFile z=new ZipFile(archive)){
            Enumeration<? extends ZipEntry> entries=z.entries();
            while(entries.hasMoreElements()){
                ZipEntry f=entries.nextElement();if(f.isDirectory())continue;
                count++;size=Math.addExact(size,Math.max(0,f.getSize()));
                if(names.length()<16000){
                    String name=f.getName().replaceAll("[\\p{Cc}\\p{Cf}]"," ");
                    names.append('\n').append(name.length()<=180?name:name.substring(0,177)+"…").append(" · ").append(f.getSize()).append(" Б");
                    shown++;
                }
            }
        }
        return ("Файлов · "+count+" · "+size+" Б\nZIP · "+archive.length()+" Б\n"+names+
                (shown<count?"\nЕщё файлов · "+(count-shown):"")).getBytes("UTF-8");
    }
}
