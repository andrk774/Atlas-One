package ru.volna;

import android.content.*;
import android.net.Uri;
import com.antonkarpenko.ffmpegkit.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class LocalMedia {
    private static final AtomicBoolean running=new AtomicBoolean();
    static void choose(Home h){
        h.choose("Локальный файл до 256 МБ • без отправки в сеть",new String[]{
            "Воспроизвести как звук • WAV","Воспроизвести как видео • MP4 до 720p"
        },n->h.pick(740+n));
    }
    static void play(Home h,Uri src,boolean video){
        if(src==null||!"content".equals(src.getScheme())||h.kids())return;
        if(!running.compareAndSet(false,true)){h.hint("Уже идёт преобразование");return;}
        h.hint("Готовлю временную копию на устройстве…");
        new Thread(()->{
            try{
                File f=convert(h,src,video);
                h.runOnUiThread(()->{
                    if(h.isFinishing()||h.isDestroyed()||h.kids()){f.delete();return;}
                    h.startActivity(new Intent(h,Player.class).putExtra("url",Uri.fromFile(f).toString())
                        .putExtra("private",true).putExtra("title","Временная копия")
                        .putExtra("temporaryMedia",true).putExtra("software",true));
                });
            }catch(Exception|LinkageError e){
                h.runOnUiThread(()->h.hint("Не удалось преобразовать файл. Проверьте кодек, размер и свободное место"));
            }finally{running.set(false);}
        }).start();
    }
    static File convert(Context c,Uri uri,boolean video)throws IOException{
        return convert(c,uri,video,null,512L<<20);
    }
    // The mixer reads interleaved signed PCM with no container header.
    static File convert(Context c,Uri uri,boolean video,File work,long limit)throws IOException{
        File dir=work==null?new File(c.getCacheDir(),"compat"):work;
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException();
        File src=File.createTempFile("source-",".bin",dir);
        try{
            try(InputStream in=c.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(src)){
                if(in==null)throw new IOException();
                byte[] buf=new byte[65536];long remaining=work==null?256L<<20:Math.min(limit,dir.getUsableSpace()-(64L<<20));int n;
                while((n=in.read(buf))!=-1){
                    if(Thread.currentThread().isInterrupted()||(remaining-=n)<0)throw new IOException();
                    out.write(buf,0,n);
                }
            }
            long cap=Math.min(limit,dir.getUsableSpace()-(64L<<20));
            if(cap<1048576)throw new IOException();
            File dst=File.createTempFile("play-",video?".mp4":work==null?".wav":".pcm",dir);
            boolean ok=false;
            try{
                String formats="mov,mp4,m4a,3gp,3g2,mj2,matroska,webm,mpeg,mpegvideo,mpegts,avi,asf,flv,ogg,rm,mxf,dv,h264,hevc,ivf,nut,wtv,mp3,aac,ac3,eac3,dts,amr,aiff,au,caf,flac,wav,w64,ape,wv,tta,dsf,iff,mpc,mpc8,tak,loas,oma,voc";
                List<String> cmd=new ArrayList<>(Arrays.asList("-nostdin","-loglevel","error","-y","-protocol_whitelist","file","-format_whitelist",formats,"-threads","2","-i",src.getPath()));
                if(video)Collections.addAll(cmd,"-map","0:V:0","-map","0:a:0?","-vf","scale=min(1280\\,iw):min(720\\,ih):force_original_aspect_ratio=decrease:force_divisible_by=2","-pix_fmt","yuv420p","-c:v","mpeg4","-q:v","4","-c:a","aac");
                else Collections.addAll(cmd,"-map","0:a:0","-c:a","pcm_s16le");
                if(work!=null)Collections.addAll(cmd,"-f","s16le");
                Collections.addAll(cmd,"-ac","2","-ar","44100","-threads","2","-fs",Long.toString(cap),dst.getPath());
                ok=ReturnCode.isSuccess(FFmpegKit.executeWithArguments(cmd.toArray(new String[0])).getReturnCode())&&dst.length()>80&&dst.length()<cap-65536;
                if(!ok)throw new IOException();
                return dst;
            }finally{if(!ok)dst.delete();}
        }finally{src.delete();}
    }
}
