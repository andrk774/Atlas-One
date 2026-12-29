package ru.kadr;

import android.graphics.*;
import android.text.*;
import java.io.*;
import java.util.*;
import org.json.*;
import static ru.kadr.Montage.*;
import static ru.kadr.CutPlan.*;

/** Text is rasterised locally. Neither caption text nor document names enter the filter language. */
final class MovieRender {
    static void run(Folio f,File dest)throws Exception{
        File dir=new File(dest.getParentFile(),"titles-"+UUID.randomUUID());
        if(!dir.mkdir())throw new IOException("Недостаточно места для титров");
        try{Studio.ff(build(f,dest,dir));}finally{Folio.erase(dir);}
    }
    static String tempo(double speed){
        if(speed<.5)return "atempo=0.5,atempo="+time(speed*2);
        if(speed>2)return "atempo=2,atempo="+time(speed/2);
        return "atempo="+time(speed);
    }
    static String fades(double duration,int first,int last){
        double a=Math.min(duration/2,first/1000d),b=Math.min(duration/2,last/1000d);
        return (a==0?"":",afade=t=in:d="+time(a))+(b==0?"":",afade=t=out:st="+time(duration-b)+":d="+time(b));
    }
    static Bitmap ribbon(JSONObject cue,int width){
        int pad=width/40;
        TextPaint p=new TextPaint(Paint.ANTI_ALIAS_FLAG);
        int font=cue.optInt("font"),style=cue.optInt("style");
        p.setTypeface(Typeface.create(new String[]{"sans-serif","serif","monospace"}[font],Typeface.BOLD));
        p.setColor(style==1?0xffffdf54:style==2?0xff172536:Color.WHITE);
        int h=0;
        StaticLayout lines;
        float textSize=width*cue.optInt("size",6)/100f;
        do{
            p.setTextSize(textSize);
            String s=cue.optString("text");
            lines=StaticLayout.Builder.obtain(s,0,s.length(),p,width-2*pad)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build();
            h=lines.getHeight();textSize*=.86f;
        }while(h>width*.47f&&textSize>=6);
        Bitmap result=Bitmap.createBitmap(width,h+pad,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(result);Paint bg=new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(new int[]{0xc0101622,0xe41a1a1a,0xf3ffffff,0xda6746c7,0x00000000}[style]);
        float longest=0;
        for(int i=0;i<lines.getLineCount();i++)longest=Math.max(longest,lines.getLineWidth(i));
        float edge=Math.max(0,(width-longest)*.5f-pad);
        c.drawRoundRect(edge,0,width-edge,h+pad,pad*.7f,pad*.7f,bg);
        c.translate(pad,pad*.5f);
        if(style==4){
            p.setColor(Color.BLACK);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(2,p.getTextSize()/10));lines.draw(c);
            p.setColor(Color.WHITE);p.setStyle(Paint.Style.FILL);
        }
        lines.draw(c);return result;
    }
    private static void videoPart(StringJoiner graph,JSONObject c,int i,double seconds,double speed,int w,int h,int rate){
        String box=w+":"+h;
        boolean photo=c.optBoolean("still"),rev=c.optBoolean("reverse");
        String v="["+i+":v]setpts=PTS-STARTPTS";
        if(rev){
            v+=",scale=640:640:force_original_aspect_ratio=decrease:force_divisible_by=2,fps=24,format=yuv420p,reverse,setpts=PTS-STARTPTS";
        }
        v+=",setpts=PTS/"+time(speed)+new String[]{"",",transpose=clock",",hflip,vflip",",transpose=cclock"}[c.optInt("turn")];
        if(c.optBoolean("mirror"))v+=",hflip";
        v+=",fps="+rate+",setsar=1";
        String crop="scale="+box+":force_original_aspect_ratio=increase:force_divisible_by=2,crop="+box;
        String fit="scale="+box+":force_original_aspect_ratio=decrease:force_divisible_by=2";
        int fill=c.optInt("fill");
        if(fill==2){
            graph.add(v+",split[bg"+i+"][front"+i+"]");
            graph.add("[bg"+i+"]"+crop+",gblur=sigma=18[soft"+i+"]");
            graph.add("[front"+i+"]"+fit+"[face"+i+"]");
            v="[soft"+i+"][face"+i+"]overlay=(W-w)/2:(H-h)/2:shortest=1";
        }else v+=","+(fill==1?crop:fit+",pad="+box+":(ow-iw)/2:(oh-ih)/2");
        v+=",setsar=1,format=yuv420p";
        if(c.optBoolean("steady")&&!photo)v+=",deshake=rx=16:ry=16:edge=mirror";
        v+=EFFECT[c.optInt("effect")];
        if(c.has("light")||c.has("contrast")||c.has("sat")){
            v+=",eq=brightness="+time(c.optInt("light")/100d)+":contrast="+time(c.optInt("contrast",100)/100d)
                +":saturation="+time(c.optInt("sat",100)/100d);
        }
        double a=c.optInt("z0",100)/100d,b=c.optInt("z1",100)/100d;
        if(a!=1||b!=1){
            int n=Math.max(1,(int)Math.round(seconds*rate)-1);
            v+=",zoompan=z='"+time(a)+"+("+time(b-a)+")*min(on/"+n+",1)':x='(iw-iw/zoom)*"+
                time(c.optInt("panX",50)/100d)+"':y='(ih-ih/zoom)*"+time(c.optInt("panY",50)/100d)
                +"':d=1:s="+w+"x"+h+":fps="+rate;
        }
        graph.add(v+",setsar=1,fps="+rate+",format=yuv420p,tpad=stop_mode=clone:stop_duration=0.3,trim=duration="
            +time(seconds)+",setpts=PTS-STARTPTS,fps="+rate+",settb=AVTB[v"+i+"]");
    }
    static String[] build(Folio f,File dest,File folder)throws Exception{
        JSONObject d=f.doc;int count=f.clips().length();
        boolean only=dest.getName().endsWith(".m4a");
        if(count==0||count>MAX)throw new IOException("Добавьте от 1 до 24 фрагментов");
        validate(d);
        int[] size=size(f);int w=size[0],h=size[1],rate=d.optInt("rate",30);
        List<String> args=new ArrayList<>();
        Collections.addAll(args,"-filter_complex_threads","1");
        StringJoiner graph=new StringJoiner(";");
        boolean sound=d.has("audio");
        for(int i=0;i<count;i++)sound|=f.clips().getJSONObject(i).optBoolean("sound");
        if(only&&!sound)throw new IOException("Добавьте звуковую дорожку");
        String v="",a="";double total=0,prev=0;
        for(int i=0;i<count;i++){
            JSONObject c=f.clips().getJSONObject(i);
            double len=length(c),speed=c.optInt("speed",100)/100d;
            if(c.getLong("start")<0||c.getLong("end")>c.getLong("duration")||c.getLong("end")-c.getLong("start")<200||speed<.25||speed>4)
                throw new IOException("Проверьте границы клипа "+(i+1));
            File file=f.file(c.getString("src"));
            if(c.optBoolean("still")){
                Collections.addAll(args,"-f","image2","-loop","1","-framerate",""+rate,"-t",time(len*speed),"-threads","1","-i",file.getPath());
            }else{
                Collections.addAll(args,"-ss",time(c.getLong("start")/1000d),"-t",time(len*speed));
                input(args,file);
            }
            if(!only)videoPart(graph,c,i,len,speed,w,h,rate);
            if(sound){
                String source=c.optBoolean("sound")?"["+i+":a]asetpts=PTS-STARTPTS,"+
                    (c.optBoolean("reverse")?"areverse,asetpts=PTS-STARTPTS,":"")+tempo(speed)
                    +",aresample=44100,aformat=sample_fmts=fltp:channel_layouts=stereo,apad":"anullsrc=r=44100:cl=stereo,aformat=sample_fmts=fltp";
                graph.add(source+",atrim=duration="+time(len)+",asetpts=PTS-STARTPTS,volume="+time(c.optInt("gain",100)/100d)
                    +fades(len,c.optInt("inFade"),c.optInt("outFade"))+"[a"+i+"]");
            }
            int j=join(f,i);
            double blend=overlap(prev,len,j);
            if(i==0){v="[v0]";a="[a0]";}
            else{
                if(!only)graph.add(v+"[v"+i+"]"+(blend==0?"concat=n=2:v=1:a=0":"xfade=transition="+TRANS[j]+
                    ":duration="+time(blend)+":offset="+time(total-blend))+",fps="+rate+",settb=AVTB[j"+i+"]");
                if(sound)graph.add(a+"[a"+i+"]"+(blend==0?"concat=n=2:v=0:a=1":"acrossfade=d="+time(blend))+"[m"+i+"]");
                v="[j"+i+"]";a="[m"+i+"]";
            }
            total+=len-blend;prev=len;
        }
        if(!only&&d.has("pip")){
            double at=d.optInt("pipAt")/1000d;
            if(at>=total)throw new IOException("Наложение начинается после конца. Измените позицию V2.");
            if(d.has("pipLength"))Collections.addAll(args,"-t",time(d.optInt("pipLength")/1000d));
            if(d.optBoolean("pipStill")){
                Collections.addAll(args,"-f","image2","-loop","1","-framerate",""+rate,"-threads","1","-i",f.file(d.getString("pip")).getPath());
            }else input(args,f.file(d.getString("pip")));
            int pct=d.optInt("pipSize",33),margin=pct>94?0:12;
            String right="W-w-"+margin,bottom="H-h-"+margin;
            String coords=new String[]{right+":"+margin,margin+":"+margin,margin+":"+bottom,right+":"+bottom}[d.optInt("corner")];
            if(pct==100)coords="(W-w)/2:(H-h)/2";
            int key=d.optInt("key");
            String alpha=key==0?"":",chromakey="+TONES[key]+":"+time(d.optInt("keyStrength",21)/100d)+":0.08";
            graph.add("["+count+":v]scale="+(w*pct/200*2)+":"+(h*pct/200*2)+
                ":force_original_aspect_ratio=decrease:force_divisible_by=2,format=yuva420p"+alpha+
                ",format=rgba,colorchannelmixer=aa="+time(d.optInt("opacity",100)/100d)+",setpts=PTS-STARTPTS+"+time(at)+"/TB[pip]");
            graph.add(v+"[pip]overlay="+coords+":eof_action=pass:repeatlast=0:enable='gte(t,"+time(at)+")'[over]");
            v="[over]";count++;
        }
        if(sound){
            graph.add(a+"volume="+time(d.optInt("volume",100)/100d)+(d.optBoolean("clean")?",highpass=f=90,afftdn=nr=10":"")+"[base]");
            a="[base]";
        }
        if(d.has("audio")){
            int at=d.optInt("audioAt"),trim=d.optInt("audioTrim");
            if(at>=total*1000||trim>=d.optInt("audioDuration",7200000))throw new IOException("Проверьте позицию и начало звука");
            Collections.addAll(args,"-ss",time(trim/1000d));
            input(args,f.file(d.getString("audio")));
            double play=Math.min(total-at/1000d,(d.optInt("audioDuration",7200000)-trim)/1000d);
            int fade=d.optInt("musicFade");
            graph.add("["+count+":a]asetpts=PTS-STARTPTS,aresample=44100,atrim=duration="+time(play)
                +fades(play,fade,fade)+",adelay="+at+":all=1,volume="+time(d.optInt("mix",65)/100d)+"[extra]");
            graph.add(a+"[extra]amix=inputs=2:duration=first:normalize=0,alimiter=limit=0.94:level=0[mixed]");a="[mixed]";count++;
        }
        JSONArray captions=titles(f);
        if(!only&&d.optBoolean("burn",true))for(int j=0;j<captions.length();j++){
            JSONObject c=captions.getJSONObject(j);
            if(c.getInt("to")>ms(f))throw new IOException("Подпись "+(j+1)+" выходит за конец видео");
            if(folder==null)throw new IOException("Нужна папка титров");
            Bitmap b=ribbon(c,Math.min(w*9/10,h));
            File image=new File(folder,"text"+j+".png");
            try{CanvasLab.save(b,image,false);}finally{b.recycle();}
            Collections.addAll(args,"-threads","1","-f","image2","-i",image.getPath());
            graph.add(v+"["+count+":v]overlay=(W-w)/2:(H-h)*"+time(c.optInt("y",82)/100d)
                +":enable='gte(t,"+time(c.getInt("at")/1000d)+")*lt(t,"+time(c.getInt("to")/1000d)+")'[title"+j+"]");
            v="[title"+j+"]";count++;
        }
        Collections.addAll(args,"-filter_complex",graph.toString());
        if(!only)Collections.addAll(args,"-map",v,"-r",""+rate,"-threads","2","-c:v","mpeg4","-q:v","3","-pix_fmt","yuv420p");
        if(sound)Collections.addAll(args,"-map",a,"-c:a","aac","-b:a","160k");
        Collections.addAll(args,"-t",time(total),"-movflags","+faststart",dest.getPath());
        return args.toArray(new String[0]);
    }
}
