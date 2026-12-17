package ru.volna;

import android.os.*;
import android.widget.*;
import android.view.*;
import android.net.Uri;
import org.videolan.libvlc.*;
import org.videolan.libvlc.util.VLCVideoLayout;
import java.util.*;

public class Multi extends Screen {
    LibVLC engine;
    ArrayList<MediaPlayer> players=new ArrayList<>();
    ArrayList<ParcelFileDescriptor> files=new ArrayList<>();
    public void onCreate(Bundle state){
        super.onCreate(state);
        ArrayList<String> urls=getIntent().getStringArrayListExtra("urls");
        if(kids()||urls==null||urls.size()<2||urls.size()>4){finish();return;}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout root=box(false);setContentView(root);
        root.addView(button("‹  Назад     •     Нажмите на видео для звука",false,v->finish()),FULL,AUTO);
        try{
            engine=new LibVLC(this);
            LinearLayout row=null;
            int cols=urls.size()==2&&getResources().getConfiguration().orientation==1?1:2;
            for(int i=0;i<urls.size();i++){
                if(i%cols==0){row=box(true);root.addView(row,new LinearLayout.LayoutParams(FULL,0,1));}
                VLCVideoLayout view=new VLCVideoLayout(this);
                row.addView(view,new LinearLayout.LayoutParams(0,FULL,1));
                MediaPlayer p=new MediaPlayer(engine);players.add(p);p.attachViews(view,null,true,false);
                Uri u=Uri.parse(urls.get(i));Media m;
                if("content".equals(u.getScheme())){
                    ParcelFileDescriptor f=getContentResolver().openFileDescriptor(u,"r");files.add(f);m=new Media(engine,f.getFileDescriptor());
                }else m=new Media(engine,u);
                m.setHWDecoderEnabled(true,false);p.setMedia(m);m.release();
                p.setEventListener(e->{if(e.type==MediaPlayer.Event.Playing)p.setVolume(players.indexOf(p)==selected?100:0);});
                view.setFocusable(true);focus(view);
                view.setOnClickListener(v->{selected=players.indexOf(p);for(MediaPlayer a:players)a.setVolume(a==p?100:0);});
            }
        }catch(Exception e){hint("Не удалось открыть один из источников");finish();}
    }
    int selected;
    protected void onStart(){super.onStart();for(MediaPlayer p:players)p.play();}
    protected void onStop(){for(MediaPlayer p:players)p.stop();super.onStop();}
    protected void onDestroy(){
        for(MediaPlayer p:players){p.setEventListener(null);p.detachViews();p.release();}
        for(ParcelFileDescriptor f:files)try{f.close();}catch(Exception ignored){}
        if(engine!=null)engine.release();super.onDestroy();
    }
}
