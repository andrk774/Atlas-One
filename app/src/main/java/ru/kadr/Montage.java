package ru.kadr;

import android.graphics.*;
import android.media.MediaMetadataRetriever;
import java.io.*;
import java.util.*;
import org.json.*;
import static ru.kadr.Folio.*;

final class Montage {
    static final String[] FILTERS={"Оригинал","Чёрно-белое","Зеркало","Яркий","Мягкий фокус","Кино","Лёд","Виньетка","Чёткость","Негатив","Плёнка"};
    static final String[] TRANSITIONS={"Склейка","Растворение","Сдвиг","Шторка","Вверх","Круг","Вспышка","В темноту","Пиксели"};
    static final String[] EFFECT={"",",hue=s=0",",hflip",",eq=contrast=1.1:saturation=1.4",",gblur=sigma=1.2",",eq=contrast=1.18:saturation=0.72,colorbalance=rs=0.06:bs=-0.04",",colorbalance=rm=-0.08:bm=0.12",",vignette",",unsharp=5:5:0.8",",negate",",eq=brightness=0.03:contrast=0.9:saturation=0.8,noise=alls=5:allf=t"};
    static final String[] TRANS={"","fade","slideleft","wipeleft","slideup","circleopen","fadewhite","fadeblack","pixelize"};
    static final int[] SPEEDS={25,50,75,100,125,150,200,300,400};
    static final String[] RATIOS={"16 × 9","9 × 16","1 × 1","4 × 5","4 × 3"};
    static final int[][] SIZES={{1280,720},{720,1280},{960,960}};
    static JSONObject inspect(File file,boolean sound)throws Exception{
        MediaMetadataRetriever m=new MediaMetadataRetriever();
        try{
            m.setDataSource(file.getPath());
            String d=m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            long ms=d==null?0:Long.parseLong(d);
            boolean audio="yes".equals(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO));
            boolean video="yes".equals(m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO));
            if(ms<200||ms>7200000||!(sound?audio:video))
                throw new IOException("Нужна дорожка от 0,2 с до 2 часов");
            return obj("src",file.getName(),"duration",ms,"start",0,"end",ms,"speed",100,"sound",audio);
        }catch(IllegalArgumentException bad){throw new IOException("Не удалось прочитать медиадорожку");}
        finally{m.release();}
    }
    static void add(Folio f,File asset,int track)throws Exception{
        JSONObject clip=inspect(asset,track==2);
        if(track==0){
            if(f.clips().length()>=CutPlan.MAX)throw new IOException("Допустимо до 24 клипов");
            f.clips().put(clip);
        }else{
            if(track==1)f.doc.remove("pipStill");
            set(f.doc,track==1?"pip":"audio",asset.getName());
            set(f.doc,track==1?"pipDuration":"audioDuration",clip.getInt("duration"));
            f.doc.remove(track==1?"pipLength":"audioTrim");
            set(f.doc,track==1?"pipAt":"audioAt",0);
        }
    }
    static double length(JSONObject clip){
        return (clip.optLong("end")-clip.optLong("start"))/(10d*clip.optInt("speed",100));
    }
    static String time(double sec){return String.format(Locale.ROOT,"%.3f",sec);}
    static double overlap(double a,double b,int transition){
        return transition==0?0:Math.min(.45,Math.min(a,b)/3);
    }
    static double duration(Folio f){
        double total=0,prev=0;
        for(int i=0;i<f.clips().length();i++){
            double t=length(f.clips().optJSONObject(i));
            total+=t-overlap(prev,t,CutPlan.join(f,i));prev=t;
        }
        return total;
    }
    static void input(List<String> args,File file){
        Collections.addAll(args,"-protocol_whitelist","file","-format_whitelist",
            "mov,mp4,m4a,3gp,3g2,mj2,matroska,webm,avi,mpeg,mpegts,mp3,aac,flac,wav,ogg,amr","-threads","2","-i",file.getPath());
    }
    static String[] video(Folio f,File dest)throws Exception{
        return MovieRender.build(f,dest,null);
    }
    static String[] animation(File folder,int fps,File target){
        List<String> args=new ArrayList<>(Arrays.asList("-framerate",""+fps,"-i",new File(folder,"frame-%03d.png").getPath()));
        if(target.getName().endsWith(".gif")){
            Collections.addAll(args,"-filter_complex_threads","1","-filter_complex",
                "split[x][y];[x]palettegen=stats_mode=single[p];[y][p]paletteuse=new=1","-loop","0");
        }else Collections.addAll(args,"-vf","pad=ceil(iw/2)*2:ceil(ih/2)*2","-c:v","mpeg4","-q:v","3","-pix_fmt","yuv420p","-movflags","+faststart");
        args.add(target.getPath());return args.toArray(new String[0]);
    }
    static void animate(Folio f,File dest)throws Exception{
        File folder=new File(dest.getParent(),"frames-"+UUID.randomUUID());
        if(!folder.mkdirs())throw new IOException("Не удалось создать папку кадров");
        try{
            for(int i=0;i<f.frames().length();i++){
                Bitmap b=CanvasLab.render(f,i);
                try{CanvasLab.save(b,new File(folder,String.format(Locale.ROOT,"frame-%03d.png",i)),false);}
                finally{b.recycle();}
            }
            Studio.ff(animation(folder,f.doc.getInt("fps"),dest));
        }finally{Folio.erase(folder);}
    }
}
