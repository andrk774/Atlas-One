package ru.kadr;

import android.graphics.*;
import android.media.MediaMetadataRetriever;
import java.io.*;
import java.util.*;
import org.json.*;
import static ru.kadr.Folio.*;

final class Montage {
    static final String[] FILTERS={"Оригинал","Чёрно-белое","Зеркало","Яркий","Мягкий фокус"};
    static final String[] TRANSITIONS={"Склейка","Растворение","Сдвиг","Шторка"};
    static final String[] EFFECT={"",",hue=s=0",",hflip",",eq=contrast=1.1:saturation=1.4",",gblur=sigma=1.2"};
    static final String[] TRANS={"","fade","slideleft","wipeleft"};
    static final int[] SPEEDS={50,75,100,125,150,200};
    static final String[] RATIOS={"16 × 9","9 × 16","1 × 1"};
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
            if(f.clips().length()>=12)throw new IOException("На шкале уже 12 клипов");
            f.clips().put(clip);
        }else{
            set(f.doc,track==1?"pip":"audio",asset.getName());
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
            total+=t-overlap(prev,t,f.doc.optInt("transition"));prev=t;
        }
        return total;
    }
    static void input(List<String> args,File file){
        Collections.addAll(args,"-protocol_whitelist","file","-format_whitelist",
            "mov,mp4,m4a,3gp,3g2,mj2,matroska,webm,avi,mpeg,mpegts,mp3,aac,flac,wav,ogg,amr","-threads","2","-i",file.getPath());
    }
    static String[] video(Folio f,File dest)throws Exception{
        int count=f.clips().length(),transition=f.doc.optInt("transition");
        if(count==0)throw new IOException("Добавьте клип на основную дорожку");
        int[] size=SIZES[f.doc.optInt("ratio")];
        String box=size[0]+":"+size[1];
        List<String> args=new ArrayList<>();
        Collections.addAll(args,"-filter_complex_threads","1");
        StringJoiner graph=new StringJoiner(";");
        boolean sound=f.doc.has("audio");
        for(int i=0;i<count;i++)sound|=f.clips().getJSONObject(i).optBoolean("sound");
        String v="",a="";
        double total=0,prev=0;
        for(int i=0;i<count;i++){
            JSONObject c=f.clips().getJSONObject(i);
            double len=length(c),speed=c.optInt("speed",100)/100d;
            if(c.optLong("start")<0||c.optLong("end")>c.optLong("duration")||len<.099||speed<.5||speed>2)
                throw new IOException("Проверьте границы клипа "+(i+1));
            Collections.addAll(args,"-ss",time(c.optLong("start")/1000d),"-t",time(len*speed));
            input(args,f.file(c.getString("src")));
            graph.add("["+i+":v]setpts=(PTS-STARTPTS)/"+time(speed)+",scale="+box+
                ":force_original_aspect_ratio=decrease:force_divisible_by=2,pad="+box+
                ":(ow-iw)/2:(oh-ih)/2,setsar=1"+EFFECT[c.optInt("effect")]+
                ",fps=30,format=yuv420p,tpad=stop_mode=clone:stop_duration=0.2,trim=duration="+time(len)+",settb=AVTB[v"+i+"]");
            if(sound){
                String source=c.optBoolean("sound")?"["+i+":a]asetpts=PTS-STARTPTS,atempo="+time(speed)
                    +",aresample=44100,aformat=sample_fmts=fltp:channel_layouts=stereo,apad":"anullsrc=r=44100:cl=stereo";
                graph.add(source+",atrim=duration="+time(len)+"[a"+i+"]");
            }
            double blend=overlap(prev,len,transition);
            if(i==0){v="[v0]";a="[a0]";}
            else{
                graph.add(v+"[v"+i+"]"+(blend==0?"concat=n=2:v=1:a=0":"xfade=transition="+TRANS[transition]+
                    ":duration="+time(blend)+":offset="+time(total-blend))+"[j"+i+"]");
                if(sound)graph.add(a+"[a"+i+"]"+(blend==0?"concat=n=2:v=0:a=1":"acrossfade=d="+time(blend))+"[m"+i+"]");
                v="[j"+i+"]";a="[m"+i+"]";
            }
            total+=len-blend;prev=len;
        }
        if(f.doc.has("pip")){
            input(args,f.file(f.doc.getString("pip")));
            String coords=new String[]{"W-w-24:24","24:24","24:H-h-24","W-w-24:H-h-24"}[f.doc.optInt("corner")];
            double at=f.doc.optInt("pipAt")/1000d;
            if(at>=total)throw new IOException("Наложение начинается после конца ролика");
            graph.add("["+count+":v]scale="+size[0]/3+":"+size[1]/3+
                ":force_original_aspect_ratio=decrease:force_divisible_by=2,setpts=PTS-STARTPTS+"+time(at)+"/TB[pip]");
            graph.add(v+"[pip]overlay="+coords+":eof_action=pass:repeatlast=0[over]");
            v="[over]";count++;
        }
        if(sound){
            graph.add(a+"volume="+time(f.doc.optInt("volume",100)/100d)+"[base]");
            a="[base]";
        }
        if(f.doc.has("audio")){
            int at=f.doc.optInt("audioAt");
            if(at>=total*1000)throw new IOException("Звук начинается после конца ролика");
            input(args,f.file(f.doc.getString("audio")));
            graph.add("["+count+":a]asetpts=PTS-STARTPTS,aresample=44100,adelay="+at+":all=1,volume="+
                time(f.doc.optInt("mix",65)/100d)+"[extra]");
            graph.add(a+"[extra]amix=inputs=2:duration=first:normalize=0,alimiter=limit=0.94[mixed]");a="[mixed]";
        }
        Collections.addAll(args,"-filter_complex",graph.toString(),"-map",v);
        if(sound)Collections.addAll(args,"-map",a,"-c:a","aac","-b:a","160k");
        Collections.addAll(args,"-t",time(total),"-r","30","-threads","2","-c:v","mpeg4","-q:v","3",
            "-pix_fmt","yuv420p","-movflags","+faststart",dest.getPath());
        return args.toArray(new String[0]);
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
