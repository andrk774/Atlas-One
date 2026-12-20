package ru.volna;

import android.media.MediaMetadataRetriever;
import android.graphics.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import android.content.*;
import java.util.concurrent.*;
import java.io.*;

final class Frames {
    final Player p;
    final ImageView preview;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    MediaMetadataRetriever reader;
    long last;
    long position;
    volatile int generation;
    Frames(Player player,FrameLayout root){
        p=player;preview=new ImageView(p);preview.setBackgroundColor(0xbb000000);preview.setVisibility(View.GONE);
        root.addView(preview,new FrameLayout.LayoutParams(p.dp(190),p.dp(110),Gravity.CENTER));
    }
    boolean local(){return "content".equals(p.uri.getScheme())||"file".equals(p.uri.getScheme());}
    Bitmap frame(long ms,int w,int h,boolean fast)throws Exception{
        if(reader==null){
            MediaMetadataRetriever candidate=new MediaMetadataRetriever();
            try{candidate.setDataSource(p,p.uri);reader=candidate;}
            finally{if(reader==null)candidate.release();}
        }
        int mode=fast?MediaMetadataRetriever.OPTION_CLOSEST_SYNC:MediaMetadataRetriever.OPTION_CLOSEST;
        if(android.os.Build.VERSION.SDK_INT>=27)return reader.getScaledFrameAtTime(ms*1000,mode,w,h);
        Bitmap raw=reader.getFrameAtTime(ms*1000,mode);
        if(raw==null)return null;
        double ratio=Math.min((double)w/raw.getWidth(),(double)h/raw.getHeight());
        if(ratio>=1)return raw;
        try{return Bitmap.createScaledBitmap(raw,Math.max(1,(int)(raw.getWidth()*ratio)),Math.max(1,(int)(raw.getHeight()*ratio)),true);}
        finally{raw.recycle();}
    }
    void show(long ms){
        if(!local()||p.music||p.flag("eco")||android.os.SystemClock.elapsedRealtime()-last<220)return;
        last=android.os.SystemClock.elapsedRealtime();int ticket=++generation;
        worker.execute(()->{
            try{
                if(ticket!=generation)return;
                Bitmap b=frame(ms,380,220,true);
                if(b==null)return;
                p.runOnUiThread(()->{
                    if(ticket!=generation){b.recycle();return;}
                    preview.setImageBitmap(b);preview.setVisibility(View.VISIBLE);
                });
            }catch(Exception|OutOfMemoryError ignored){}
        });
    }
    void hide(){generation++;preview.setVisibility(View.GONE);preview.setImageDrawable(null);}
    void export(boolean gif){
        if(!local()||p.music){p.hint("Выберите видео с устройства");return;}
        position=Math.max(0,p.player.getTime());
        try{p.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(gif?"image/gif":"image/png")
                .putExtra(Intent.EXTRA_TITLE,"Volna-"+position+(gif?".gif":".png")),gif?31:30);}
        catch(Exception e){p.hint("Сохранение недоступно");}
    }
    void write(Uri dest,boolean animated){
        p.hint("Подготовка кадров…");
        long start=position;
        worker.execute(()->{
            try(OutputStream stream=new BufferedOutputStream(p.getContentResolver().openOutputStream(dest,"wt"))){
                if(!animated){
                    Bitmap b=frame(start,1920,1080,false);
                    if(b==null)throw new IOException();
                    try{if(!b.compress(Bitmap.CompressFormat.PNG,100,stream))throw new IOException();}
                    finally{b.recycle();}
                }else{
                    Gif gif=null;
                    int[] pixels=null;
                    for(int i=0;i<20;i++){
                        Bitmap b=frame(start+150*i,480,320,false);if(b==null)break;
                        int w=b.getWidth(),h=b.getHeight();
                        try{
                            if(gif==null){gif=new Gif(stream,w,h);pixels=new int[w*h];}
                            b.getPixels(pixels,0,w,0,0,w,h);
                        }finally{b.recycle();}
                        gif.frame(pixels,w,h);
                    }
                    if(gif==null)throw new IOException();gif.end();
                }
                stream.flush();p.runOnUiThread(()->p.hint("Сохранено"));
            }catch(Exception|OutOfMemoryError e){p.runOnUiThread(()->p.hint("Не удалось извлечь кадр"));}
        });
    }
    void release(){hide();worker.execute(()->{if(reader!=null)try{reader.release();}catch(Exception ignored){}});worker.shutdown();}
}
