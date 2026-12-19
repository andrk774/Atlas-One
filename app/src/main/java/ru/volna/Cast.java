package ru.volna;

import android.app.*;
import android.content.*;
import android.hardware.display.DisplayManager;
import android.net.wifi.WifiManager;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.videolan.libvlc.*;
import org.videolan.libvlc.util.VLCVideoLayout;

final class Cast {
    final Player p;
    final List<RendererDiscoverer> services=new ArrayList<>();
    final List<RendererItem> devices=new ArrayList<>();
    WifiManager.MulticastLock multicast;
    Presentation screen;
    RendererItem remote;
    String target="";
    long restore=-1;
    boolean resumeAfterSettings;
    int searchId;
    Runnable searchTimeout;
    Cast(Player p){this.p=p;}
    boolean connected(){return screen!=null||remote!=null;}
    void show(){
        if(p.hidden||p.kids())return;
        if(p.requested){p.hint("Остановите запись перед сменой экрана");return;}
        p.choose("На другой экран",new String[]{"Miracast • беспроводной экран","Google Cast • Chromecast","Подключённые дисплеи • HDMI / Wi-Fi","Другие приёмники • DLNA","Вернуть на телефон"},i->{
            if(i==0)miracast();
            if(i==1||i==3)discover(i==1);
            if(i==2)displays();
            if(i==4){
                if(connected())route(null,null);
                else p.hint("Для отключения зеркалирования откройте настройки Miracast");
            }
        });
    }
    void miracast(){
        new ru.tools.FieldDialog(p).setTitle("Miracast").setMessage("Включите Miracast на телевизоре. В настройках телефона выберите телевизор и вернитесь в плеер. Если доступно только зеркалирование, разверните видео. На некоторых устройствах экран называется Smart View или Беспроводная проекция.")
            .setPositiveButton("Подключить",(d,n)->{
                resumeAfterSettings=p.player.isPlaying();
                for(String action:new String[]{"android.settings.WIFI_DISPLAY_SETTINGS",android.provider.Settings.ACTION_CAST_SETTINGS,android.provider.Settings.ACTION_DISPLAY_SETTINGS}){
                    try{p.startActivity(new Intent(action));return;}catch(RuntimeException ignored){}
                }
                resumeAfterSettings=false;p.hint("Откройте беспроводной экран в быстрых настройках");
            }).setNeutralButton("Уже подключён",(d,i)->displays()).setNegativeButton("Закрыть",null).show();
    }
    void displays(){
        Display[] available=p.getSystemService(DisplayManager.class).getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION);
        if(available.length==0){p.hint("Отдельных дисплеев нет. При зеркалировании видео уже видно на телевизоре");return;}
        p.choose("Вывести видео",Arrays.stream(available).map(Display::getName).toArray(String[]::new),i->route(available[i],null));
    }
    void route(Display display,RendererItem item){
        if(p.player==null||p.requested)return;
        if(item!=null&&!item.retain()){p.hint("Приёмник отключён");return;}
        long pos=p.player.isSeekable()?p.player.getTime():0;
        restore=pos>1000?pos:-1;
        p.player.stop();
        if(screen!=null){
            Presentation old=screen;screen=null;
            p.player.detachViews();old.dismiss();p.player.attachViews(p.video,null,true,false);
        }
        if(remote!=null){p.player.setRenderer(null);remote.release();remote=null;}
        target="";
        if(display!=null){
            Presentation next=new Presentation(p,display);
            VLCVideoLayout video=new VLCVideoLayout(next.getContext());
            next.setContentView(video);next.setOnDismissListener(d->{if(screen==next&&p.player!=null&&!p.isFinishing())route(null,null);});
            try{
                next.show();screen=next;
                p.player.detachViews();p.player.attachViews(video,null,true,false);
                target=display.getName();
            }catch(RuntimeException ex){
                screen=null;next.dismiss();p.player.detachViews();p.player.attachViews(p.video,null,true,false);
                p.hint("Дисплей недоступен");
            }
        }else if(item!=null){
            if(p.player.setRenderer(item)==0){remote=item;target=item.displayName==null?item.name:item.displayName;}
            else{item.release();p.hint("Приёмник не принял подключение");}
        }
        p.ended=false;p.player.play();p.controls(true);
    }
    void playing(){
        if(restore>0&&p.player.isSeekable()){p.player.setTime(restore);restore=-1;}
        p.status.setText(connected()?"На другом экране\n"+target:"");
    }
    void discover(boolean google){
        releaseDiscovery();
        int search=searchId;
        ArrayAdapter<String> list=new ArrayAdapter<>(ru.tools.Fields.light(p),android.R.layout.simple_list_item_1);
        list.add("Поиск в текущей сети Wi-Fi…");
        AlertDialog dialog=new ru.tools.FieldDialog(p).setTitle(google?"Google Cast • Chromecast":"Сетевые приёмники")
            .setAdapter(list,(d,i)->{if(search==searchId&&i>=0&&i<devices.size())route(null,devices.get(i));})
            .setNeutralButton("Повторить",(d,n)->p.handler.post(()->{
                if(!p.isFinishing()&&!p.isDestroyed())discover(google);
            })).setNegativeButton("Закрыть",null).create();
        dialog.setOnDismissListener(d->{if(search==searchId)releaseDiscovery();});dialog.show();
        try{
            WifiManager wifi=(WifiManager)p.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if(wifi!=null){multicast=wifi.createMulticastLock("VolnaCast");multicast.setReferenceCounted(false);multicast.acquire();}
            for(RendererDiscoverer.Description desc:RendererDiscoverer.list(p.engine)){
                RendererDiscoverer service=new RendererDiscoverer(p.engine,desc.name);services.add(service);
                service.setEventListener(e->{
                    if(search!=searchId||!dialog.isShowing())return;
                    RendererItem item=e.getItem();
                    if(item==null)return;
                    if(google&&!(item.type+" "+item.name).toLowerCase(Locale.ROOT).contains("cast"))return;
                    if(e.type==RendererDiscoverer.Event.ItemAdded&&!devices.contains(item)&&item.retain())devices.add(item);
                    else if(e.type==RendererDiscoverer.Event.ItemDeleted){
                        int i=devices.indexOf(item);if(i>=0)devices.remove(i).release();
                    }
                    list.clear();for(RendererItem r:devices)list.add(r.displayName==null?r.name:r.displayName);
                    if(devices.isEmpty())list.add("Поиск в текущей сети Wi-Fi…");
                });
                service.start();
            }
            searchTimeout=()->{
                if(search==searchId&&dialog.isShowing()&&devices.isEmpty()){
                    list.clear();list.add("Устройства не найдены. Проверьте, что оба устройства в одной сети и изоляция клиентов отключена.");
                }
            };
            p.handler.postDelayed(searchTimeout,10000);
        }catch(Exception|LinkageError e){dialog.dismiss();p.hint("Обнаружение устройств недоступно");}
    }
    void releaseDiscovery(){
        searchId++;
        if(searchTimeout!=null){p.handler.removeCallbacks(searchTimeout);searchTimeout=null;}
        for(RendererDiscoverer d:services){
            try{d.setEventListener(null);d.stop();}catch(RuntimeException|LinkageError ignored){}
            try{d.release();}catch(RuntimeException|LinkageError ignored){}
        }
        services.clear();
        for(RendererItem r:devices)try{r.release();}catch(RuntimeException|LinkageError ignored){}
        devices.clear();
        try{if(multicast!=null&&multicast.isHeld())multicast.release();}
        catch(RuntimeException ignored){}finally{multicast=null;}
    }
    void release(){
        releaseDiscovery();
        if(screen!=null){Presentation old=screen;screen=null;old.dismiss();}
        if(remote!=null){remote.release();remote=null;}
    }
}
