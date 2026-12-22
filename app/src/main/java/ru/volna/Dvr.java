package ru.volna;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.widget.Toast;
import java.io.*;
import java.net.*;
import java.util.*;
import org.videolan.libvlc.*;
public class Dvr extends Service {
    static long estimate(int kbps,long ms){
        return (long)Math.ceil(kbps*(double)ms*1.15/(8*1048576));
    }
    static final long RESERVE=64L<<20;
    static final Map<String,File> active=new java.util.concurrent.ConcurrentHashMap<>();
    final Map<String,MediaPlayer> players=new HashMap<>();
    LibVLC engine;PowerManager.WakeLock wake;
    Handler handler=new Handler(Looper.getMainLooper());
    public IBinder onBind(Intent i){return null;}
    public int onStartCommand(Intent i,int flags,int startId){
        if(i==null||"stop".equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
        String url=i.getStringExtra("url");
        String path=i.getStringExtra("dir");
        if(!Playlist.valid(url)||path==null||path.isEmpty()){
            if(active.isEmpty())stopSelf(startId);
            message("Для записи нужны канал и папка");return START_NOT_STICKY;
        }
        if(active.containsKey(url)){end(url);return START_NOT_STICKY;}
        if(active.size()>=3){message("Лимит • три канала");return START_NOT_STICKY;}
        File dir=new File(path);
        if(!dir.isDirectory()||dir.getUsableSpace()<RESERVE){
            if(active.isEmpty())stopSelf(startId);
            message("Недостаточно места для записи");return START_NOT_STICKY;
        }
        boolean shift=i.getBooleanExtra("shift",false);
        File dest=shift?new File(dir,"Delay-"+System.currentTimeMillis()+".ts"):dir;
        active.put(url,dest);
        try{
            notice();
            if(wake==null){
                wake=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"volna:record");
                wake.acquire(6*3600000L);handler.postDelayed(()->stopSelf(),6*3600000L);
            }
            if(shift)new Thread(()->buffer(url,dest)).start();
            else{
                if(engine==null)engine=new LibVLC(this);
                MediaPlayer player=new MediaPlayer(engine);players.put(url,player);
                Media m=new Media(engine,Uri.parse(url));
                try{m.addOption(":vout=dummy");m.addOption(":aout=dummy");player.setMedia(m);}
                finally{m.release();}
                player.setEventListener(e->{
                    if(players.get(url)!=player)return;
                    if(e.type==MediaPlayer.Event.Playing){player.setVolume(0);if(!player.record(dir.getPath()))end(url);}
                    if(e.type==MediaPlayer.Event.EndReached||e.type==MediaPlayer.Event.EncounteredError)end(url);
                });player.play();
                long until=i.getLongExtra("until",0);
                handler.post(new Runnable(){
                    public void run(){
                        if(players.get(url)!=player)return;
                        long remaining=until>0?until-System.currentTimeMillis():Long.MAX_VALUE;
                        if(remaining<=0||dir.getUsableSpace()<RESERVE){
                            message(remaining<=0?"Запись завершена по таймеру":"Запись остановлена. Мало места");
                            end(url);
                        }else handler.postDelayed(this,Math.min(10000,remaining));
                    }
                });
            }
        }catch(Exception|LinkageError e){end(url);message("Ошибка запуска записи");}
        return START_NOT_STICKY;
    }
    void buffer(String url,File dest){
        try{
            HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(15000);
            try(DataInputStream in=new DataInputStream(c.getInputStream())){
                byte[] packet=new byte[188*3];in.readFully(packet);
                if(packet[0]!=71||packet[188]!=71||packet[376]!=71)throw new IOException();
                if(active.get(url)!=dest)return;
                try(OutputStream out=new BufferedOutputStream(new FileOutputStream(dest))){
                    out.write(packet);byte[] bytes=new byte[65536];int n;
                    while(active.get(url)==dest&&dest.length()<(2L<<30)&&dest.getUsableSpace()>(64L<<20)&&(n=in.read(bytes))>0)out.write(bytes,0,n);
                }
            }finally{c.disconnect();}
        }catch(Exception e){handler.post(()->{if(active.get(url)==dest)message("Для буфера нужен прямой MPEG-TS по HTTP(S)");});}
        finally{handler.post(()->{if(active.get(url)==dest)end(url);});}
    }
    void message(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void notice(){
        getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("dvr","Запись эфира",NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,Dvr.class).setAction("stop"),PendingIntent.FLAG_IMMUTABLE);
        startForeground(93,new Notification.Builder(this,"dvr").setSmallIcon(android.R.drawable.presence_video_online).setContentTitle("Волна • запись каналов • "+active.size())
            .setOngoing(true).addAction(new Notification.Action.Builder(null,"Остановить всё",stop).build()).build());
    }
    static void closePlayer(MediaPlayer player){
        if(player==null)return;
        try{player.setEventListener(null);}catch(RuntimeException|LinkageError ignored){}
        try{player.record(null);}catch(RuntimeException|LinkageError ignored){}
        try{player.stop();}catch(RuntimeException|LinkageError ignored){}
        try{player.release();}catch(RuntimeException|LinkageError ignored){}
    }
    void end(String url){
        active.remove(url);MediaPlayer player=players.remove(url);
        closePlayer(player);
        if(active.isEmpty())stopSelf();else notice();
    }
    public void onDestroy(){
        handler.removeCallbacksAndMessages(null);active.clear();
        for(MediaPlayer player:players.values())closePlayer(player);
        players.clear();
        try{if(engine!=null)engine.release();}catch(RuntimeException|LinkageError ignored){}
        try{if(wake!=null&&wake.isHeld())wake.release();}finally{super.onDestroy();}
    }
}
