package ru.volna;

import android.graphics.Color;
import android.os.SystemClock;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;

/** Shares the player's FFT. Only a colour command is sent to a selected local WLED. */
final class Rhythm {
    static final class Detector {
        private double average=0.025;
        private long last=-1000;
        boolean beat(byte[] fft,long now){
            if(fft==null||fft.length<8)return false;
            int end=Math.min(fft.length,14);
            double energy=0;
            for(int i=2;i<end;i++)energy+=fft[i]*fft[i];
            energy=Math.sqrt(energy/(end-2))/128;
            boolean hit=energy>Math.max(.025,average*1.45)&&now-last>=550;
            average+=.16*(energy-average);
            if(hit)last=now;
            return hit;
        }
    }
    private final AtomicBoolean busy=new AtomicBoolean();
    private final ExecutorService work=Executors.newSingleThreadExecutor();
    final String ip;
    private final Player owner;
    private final LightStore lights;
    private final Detector detector=new Detector();
    private volatile boolean active=true;
    private int step;
    Rhythm(Player p,String ip){this.ip=ip;owner=p;lights=new LightStore(p);}
    static int brightness(int hour,int limit){return hour>=22||hour<7?Math.min(45,Math.max(1,limit)):45;}
    void sample(byte[] fft){
        if(!active||owner.background||owner.hidden||owner.kids()||owner.player==null||!owner.player.isPlaying())return;
        if(!detector.beat(fft,SystemClock.elapsedRealtime())||!busy.compareAndSet(false,true))return;
        int color=Color.HSVToColor(new float[]{(step++*47)%360,.8f,1});
        if(work.isShutdown()){busy.set(false);return;}
        try{work.execute(()->{
            try{
                Thread.sleep(Math.max(0,Math.min(500,owner.prefs().getInt("beatDelay",0))));
                if(!active||owner.hidden||owner.background)return;
                int level=brightness(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY),owner.prefs().getInt("beatNight",45));
                if(!lights.devices().contains(ip))throw new IllegalStateException();
                org.json.JSONObject request=new LightScene(color,level,0,0,50).wled();
                if(active&&!Thread.currentThread().isInterrupted())ru.atlas.Lights.exchange(ip,request);
            }catch(Exception e){
                owner.runOnUiThread(()->{
                    if(!active||owner.isDestroyed()||owner.audio.rhythm!=this)return;
                    owner.audio.stopRhythm();
                    owner.hint("Нет подтверждения от WLED. Синхронизация остановлена.");
                    if(owner.center!=null)owner.center.refreshLight();
                });
            }finally{busy.set(false);}
        });}catch(java.util.concurrent.RejectedExecutionException stopped){busy.set(false);}
    }
    void close(){active=false;work.shutdownNow();}
}
