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
    Audio(Player owner,List<String> options){
        p=owner;
        session=p.getSystemService(AudioManager.class).generateAudioSessionId();
        if(session>0){options.add("--aout=audiotrack");options.add("--audiotrack-session-id="+session);}
        String sound=p.prefs().getString("sound","");
        if(sound.equals("space"))options.add("--audio-filter=spatializer");
        if(sound.equals("normalize"))options.add("--audio-filter=normvol");
    }
    void load(){
        if(eq==null)eq=Equalizer.create();
        if(eq==null)return;
        try{
            JSONArray data=new JSONArray(p.prefs().getString("eq:"+p.extra.route,p.prefs().getString("eq","[]")));
            for(int i=0;i<Equalizer.getBandCount();i++)eq.setAmp(i,(float)Math.max(-20,Math.min(20,data.optDouble(i,0))));
            p.player.setEqualizer(eq);
        }catch(Exception ignored){}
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
        if(meter!=null){release();return;}
        if(session<=0){p.hint("Аудиосессия недоступна");return;}
        if(p.checkSelfPermission("android.permission.RECORD_AUDIO")!=0){
            new ru.tools.FieldDialog(p).setTitle("Спектр звука").setMessage("Android требует разрешение на аудио для анализа частот. Анализируется только сессия плеера. Данные не сохраняются.")
                .setPositiveButton("Продолжить",(d,n)->p.requestPermissions(new String[]{"android.permission.RECORD_AUDIO"},46)).setNegativeButton("Отмена",null).show();
            return;
        }
        try{
            meter=new Visualizer(session);
            meter.setCaptureSize(Visualizer.getCaptureSizeRange()[1]);
            int result=meter.setDataCaptureListener(new Visualizer.OnDataCaptureListener(){
                public void onWaveFormDataCapture(Visualizer v,byte[] data,int rate){}
                public void onFftDataCapture(Visualizer v,byte[] data,int rate){
                    if(data==null||data.length<4)return;
                    float[] spectrum=new float[96];
                    for(int i=0;i<96;i++){
                        int k=2*(int)Math.pow(data.length/2-1,i/95d);
                        spectrum[i]=(float)(Math.log1p(Math.hypot(data[k],data[k+1]))/5);
                    }
                    p.art.bins=spectrum;p.art.postInvalidate();
                }
            },Math.min(20000,Visualizer.getMaxCaptureRate()),false,true);
            if(result!=0||meter.setEnabled(true)!=0)throw new IllegalStateException();
            p.hint("Спектр включён");
        }catch(Exception|LinkageError e){release();p.hint("Устройство не поддерживает визуализатор этой сессии");}
    }
    void release(){if(meter!=null){meter.release();meter=null;}p.art.bins=null;}
}
