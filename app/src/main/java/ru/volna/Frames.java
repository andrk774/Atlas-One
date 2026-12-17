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
    int generation;
    Frames(Player player,FrameLayout root){
        p=player;preview=new ImageView(p);preview.setBackgroundColor(0xbb000000);preview.setVisibility(View.GONE);
        root.addView(preview,new FrameLayout.LayoutParams(p.dp(190),p.dp(110),Gravity.CENTER));
    }
    boolean local(){return "content".equals(p.uri.getScheme())||"file".equals(p.uri.getScheme());}
    Bitmap frame(long ms,int w,int h,boolean fast)throws Exception{
        if(reader==null){reader=new MediaMetadataRetriever();reader.setDataSource(p,p.uri);}
        return reader.getScaledFrameAtTime(ms*1000,fast?MediaMetadataRetriever.OPTION_CLOSEST_SYNC:MediaMetadataRetriever.OPTION_CLOSEST,w,h);
    }
    void show(long ms){
        if(!local()||p.music||p.flag("eco")||android.os.SystemClock.elapsedRealtime()-last<220)return;
        last=android.os.SystemClock.elapsedRealtime();int ticket=++generation;
        worker.execute(()->{
            try{
                Bitmap b=frame(ms,380,220,true);
                p.runOnUiThread(()->{if(ticket==generation&&b!=null){preview.setImageBitmap(b);preview.setVisibility(View.VISIBLE);}});
            }catch(Exception ignored){}
        });
    }
    void hide(){generation++;preview.setVisibility(View.GONE);}
    void export(boolean gif){
        if(!local()||p.music){p.hint("Выберите видео с устройства");return;}
        position=Math.max(0,p.player.getTime());
        try{p.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(gif?"image/gif":"image/png")
                .putExtra(Intent.EXTRA_TITLE,"Volna-"+position+(gif?".gif":".png")),gif?31:30);}
        catch(Exception e){p.hint("Сохранение недоступно");}
    }
    void write(Uri dest,boolean animated){
        p.hint("Подготовка кадров…");
        worker.execute(()->{
            try(OutputStream stream=new BufferedOutputStream(p.getContentResolver().openOutputStream(dest,"wt"))){
                if(!animated){
                    Bitmap b=frame(position,1920,1080,false);
                    if(b==null||!b.compress(Bitmap.CompressFormat.PNG,100,stream))throw new IOException();
                }else{
                    Gif gif=null;
                    for(int i=0;i<20;i++){
                        Bitmap b=frame(position+150*i,480,320,false);if(b==null)break;
                        int w=b.getWidth(),h=b.getHeight();
                        if(gif==null)gif=new Gif(stream,w,h);
                        int[] pixels=new int[w*h];b.getPixels(pixels,0,w,0,0,w,h);gif.frame(pixels,w,h);
                    }
                    if(gif==null)throw new IOException();gif.end();
                }
                stream.flush();p.runOnUiThread(()->p.hint("Сохранено"));
            }catch(Exception e){p.runOnUiThread(()->p.hint("Не удалось извлечь кадр"));}
        });
    }
    void release(){hide();worker.execute(()->{if(reader!=null)try{reader.release();}catch(Exception ignored){}});worker.shutdown();}
}
