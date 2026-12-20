package ru.volna;

import android.app.*;
import android.widget.*;
import android.media.audiofx.Visualizer;
import android.media.AudioManager;
import org.videolan.libvlc.MediaPlayer.Equalizer;
import java.util.*;
import org.json.*;

final class Audio {
    final Player p;
    final int session;
    Equalizer eq;
    Visualizer meter;
    final PlayerEffects effects;
    Rhythm rhythm;
    boolean spectrumOn;
    Audio(Player owner,List<String> options){
        p=owner;
        AudioManager manager=p.getSystemService(AudioManager.class);
        session=manager.generateAudioSessionId();
        effects=new PlayerEffects(session,manager);
        if(session>0){options.add("--aout=audiotrack");options.add("--audiotrack-session-id="+session);}
        String sound=p.prefs().getString("sound","");
        if(sound.equals("space"))options.add("--audio-filter=spatializer");
        if(sound.equals("normalize"))options.add("--audio-filter=normvol");
    }
    void load(){
        AudioTuning t=new AudioTuning(p.prefs(),p.extra.route);
        effects.update(t);
        setBands(t);
    }
    boolean setBands(AudioTuning t){
        try{
            if(eq==null)eq=Equalizer.create();
            if(eq==null||p.player==null)return false;
            for(int i=0;i<Math.min(t.bands.length,Equalizer.getBandCount());i++)
                if(!eq.setAmp(i,t.bands[i]))return false;
            return p.player.setEqualizer(eq);
        }catch(RuntimeException|LinkageError e){return false;}
    }
    void apply(){
        JSONArray arr=new JSONArray();
        for(int i=0;i<Equalizer.getBandCount();i++)arr.put(Math.round(eq.getAmp(i)));
        p.prefs().edit().putString("eq:"+p.extra.route,arr.toString()).apply();p.player.setEqualizer(eq);
    }
    void equalizer(){
        if(eq==null){p.hint("Эквалайзер недоступен");return;}
        LinearLayout l=p.box(false);ScrollView scroll=new ScrollView(p);scroll.addView(l);
        for(int i=0;i<Equalizer.getBandCount();i++){
            final int band=i;
            LinearLayout row=p.box(true);
            row.addView(p.label("  "+Math.round(Equalizer.getBandFrequency(i))+" Гц",13,0xffffffff),p.dp(84),p.dp(48));
            SeekBar bar=new SeekBar(p);bar.setMax(40);bar.setProgress(Math.round(eq.getAmp(i))+20);
            p.flex(row,bar);
            TextView value=p.label((bar.getProgress()-20)+" дБ",13,0xffffffff);row.addView(value,p.dp(60),-2);
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar b){}
                public void onStopTrackingTouch(SeekBar b){}
                public void onProgressChanged(SeekBar b,int pos,boolean user){
                    if(user){eq.setAmp(band,pos-20);value.setText((pos-20)+" дБ");apply();}
                }
            });l.addView(row,-1,-2);
        }
        new ru.tools.FieldDialog(p).setTitle("Эквалайзер • "+p.extra.route).setView(scroll).setPositiveButton("Готово",null)
            .setNegativeButton("Профили",(d,n)->p.extra.profiles())
            .setNeutralButton("Пресеты",(d,n)->p.choose("Эквалайзер",new String[]{"Сбросить","Усилить бас","Чёткая речь","Мягкий фон"},i->{
                int[][] levels={{0,0,0,0,0,0,0,0,0,0},{6,5,3,1,0,0,0,0,0,0},{-6,-4,-2,1,3,5,4,2,0,-1},{-6,-4,0,0,0,0,-1,-3,-6,-9}};
                for(int j=0;j<Math.min(10,Equalizer.getBandCount());j++)eq.setAmp(j,levels[i][j]);
                apply();equalizer();
            })).show();
    }
    void spectrum(){
        if(spectrumOn){spectrumOn=false;p.art.bins=null;if(rhythm==null)releaseMeter();return;}
        if(session<=0){p.hint("Аудиосессия недоступна");return;}
        if(p.checkSelfPermission("android.permission.RECORD_AUDIO")!=0){
            new ru.tools.FieldDialog(p).setTitle("Спектр звука").setMessage("Android требует разрешение на аудио для анализа частот. Анализируется только сессия плеера. Данные не сохраняются.")
                .setPositiveButton("Продолжить",(d,n)->p.requestPermissions(new String[]{"android.permission.RECORD_AUDIO"},46)).setNegativeButton("Отмена",null).show();
            return;
        }
        spectrumOn=ensureMeter();
        if(spectrumOn)p.hint("Спектр включён");
    }
    boolean startRhythm(String ip){
        if(p.hidden||p.kids()||!LightStore.wled(ip)||!new LightStore(p).devices().contains(ip))return false;
        stopRhythm();
        if(!ensureMeter())return false;
        rhythm=new Rhythm(p,ip);
        return true;
    }
    void stopRhythm(){
        if(rhythm!=null){rhythm.close();rhythm=null;}
        if(!spectrumOn)releaseMeter();
    }
    private boolean ensureMeter(){
        if(meter!=null)return true;
        if(session<=0){p.hint("Аудиосессия недоступна");return false;}
        try{
            meter=new Visualizer(session);
            meter.setCaptureSize(Visualizer.getCaptureSizeRange()[1]);
            int result=meter.setDataCaptureListener(new Visualizer.OnDataCaptureListener(){
                public void onWaveFormDataCapture(Visualizer v,byte[] data,int rate){}
                public void onFftDataCapture(Visualizer v,byte[] data,int rate){
                    if(v!=meter||data==null||data.length<4)return;
                    if(rhythm!=null)rhythm.sample(data);
                    if(!spectrumOn)return;
                    float[] spectrum=new float[96];
                    for(int i=0;i<96;i++){
                        int k=2*(int)Math.pow(data.length/2-1,i/95d);
                        spectrum[i]=(float)(Math.log1p(Math.hypot(data[k],data[k+1]))/5);
                    }
                    p.art.bins=spectrum;p.art.postInvalidate();
                }
            },Math.min(16000,Visualizer.getMaxCaptureRate()),false,true);
            if(result!=0||meter.setEnabled(true)!=0)throw new IllegalStateException();
            return true;
        }catch(Exception|LinkageError e){
            releaseMeter();p.hint("Устройство не поддерживает визуализатор этой сессии");return false;
        }
    }
    private void releaseMeter(){
        Visualizer old=meter;meter=null;
        if(old!=null)try{old.release();}catch(RuntimeException ignored){}
        p.art.bins=null;
    }
    void release(){spectrumOn=false;stopRhythm();effects.close();}
}
