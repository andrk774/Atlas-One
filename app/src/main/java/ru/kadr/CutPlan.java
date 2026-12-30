package ru.kadr;

import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.nio.charset.StandardCharsets;
import org.json.*;
import static ru.kadr.Folio.*;
import static ru.kadr.Montage.*;

/** Project times are in ms. Source trims stay in unscaled, forward media time. */
final class CutPlan {
    static final int MAX=24, MAX_TITLES=60;
    static final int[] FPS={24,25,30,50,60};
    static final String[] EXPORT={"480p","720p","1080p"};
    static final String[] FILL={"Вписать","Заполнить","На размытом фоне"};
    static final String[] KEY={"Без вырезания","Зелёный","Синий","Чёрный","Белый"};
    static final String[] TONES={"","0x00ff00","0x0000ff","0x000000","0xffffff"};
    static final String[] STYLES={"Белый на тёмном","Жёлтый акцент","Тёмный на светлом","Сиреневый","Белый с контуром"};
    static int[] size(Folio f){
        int r=f.doc.optInt("ratio"), q=f.doc.optInt("quality",1);
        int edge=new int[]{480,720,1080}[q],wide=new int[]{854,1280,1920}[q];
        int sq=new int[]{640,960,1080}[q];
        switch(r){
            case 0:return new int[]{wide,edge};
            case 1:return new int[]{edge,wide};
            case 2:return new int[]{sq,sq};
            case 3:return new int[]{edge,edge*5/4};
            default:return new int[]{edge*4/3,edge};
        }
    }
    static int join(Folio f,int i){
        return i==0?0:f.clips().optJSONObject(i).optInt("in",f.doc.optInt("transition"));
    }
    static int ms(Folio f){return (int)Math.round(duration(f)*1000);}
    static int start(Folio f,int index){
        double pos=0;
        for(int i=0;i<index;i++){
            double prev=length(f.clips().optJSONObject(i));
            pos+=prev-overlap(prev,length(f.clips().optJSONObject(i+1)),join(f,i+1));
        }
        return (int)Math.round(pos*1000);
    }
    static int at(Folio f,int cursor){
        for(int i=f.clips().length()-1;i>0;i--)if(start(f,i)<=cursor)return i;
        return 0;
    }
    static int source(JSONObject c,int local){
        int delta=(int)Math.round((double)local*c.optInt("speed",100)/100d);
        return Math.max(c.optInt("start"),Math.min(c.optInt("end")-1,c.optBoolean("reverse")?
                c.optInt("end")-1-delta:c.optInt("start")+delta));
    }
    static void replace(Folio f,int index,JSONObject... entries)throws Exception{
        if(index<0||index>f.clips().length()||f.clips().length()-(index<f.clips().length()?1:0)+entries.length>MAX)throw new IOException("Допустимо до "+MAX+" фрагментов");
        JSONArray next=new JSONArray();
        for(int i=0;i<f.clips().length();i++){
            if(i==index){for(JSONObject c:entries)next.put(c);}
            else next.put(f.clips().get(i));
        }
        if(index==f.clips().length())for(JSONObject c:entries)next.put(c);
        set(f.doc,"clips",next);
    }
    static void split(Folio f,int i,int local)throws Exception{
        JSONObject a=copy(f.clips().getJSONObject(i)),b=copy(a);
        boolean rev=a.optBoolean("reverse");
        int cut=source(a,local)+(rev?1:0);
        if(cut-a.getInt("start")<200||a.getInt("end")-cut<200)
            throw new IOException("Передвиньте указатель внутрь клипа. С каждой стороны нужно 0,2 с исходника.");
        double progress=local/(length(a)*1000);
        int zoom=a.optInt("z0",100)+(int)Math.round((a.optInt("z1",100)-a.optInt("z0",100))*progress);
        set(a,rev?"start":"end",cut);set(b,rev?"end":"start",cut);
        set(a,"z1",zoom);set(b,"z0",zoom);set(b,"in",0);
        set(a,"outFade",0);set(b,"inFade",0);
        replace(f,i,a,b);
    }
    static void ramp(Folio f,int i,int[] speeds)throws Exception{
        JSONObject c=f.clips().getJSONObject(i);
        int from=c.getInt("start"),span=c.getInt("end")-from;
        if(span<600||speeds.length!=3)throw new IOException("Для трёх участков нужно 0,6 с исходника");
        JSONObject[] out=new JSONObject[3];
        int z=c.optInt("z0",100),dz=c.optInt("z1",100)-z;
        for(int j=0;j<3;j++){
            JSONObject part=out[j]=copy(c);
            int k=c.optBoolean("reverse")?2-j:j;
            set(part,"start",from+span*k/3);set(part,"end",from+span*(k+1)/3);set(part,"speed",speeds[j]);
            set(part,"z0",z+dz*j/3);set(part,"z1",z+dz*(j+1)/3);
            if(j>0){set(part,"in",0);set(part,"inFade",0);}
            if(j<2)set(part,"outFade",0);
        }
        replace(f,i,out);
    }
    static JSONObject photo(String src,int ms){
        return obj("src",src,"still",true,"sound",false,"start",0,"end",ms,"duration",ms,"speed",100);
    }
    static Bitmap frame(File file,long ms)throws Exception{
        MediaMetadataRetriever r=new MediaMetadataRetriever();
        try{
            r.setDataSource(file.getPath());
            int w=Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            int h=Integer.parseInt(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            float s=Math.min(1f,1440f/Math.max(w,h));
            Bitmap b=android.os.Build.VERSION.SDK_INT>=27?
                r.getScaledFrameAtTime(ms*1000,MediaMetadataRetriever.OPTION_CLOSEST,Math.max(1,Math.round(w*s)),Math.max(1,Math.round(h*s))):
                r.getFrameAtTime(ms*1000,MediaMetadataRetriever.OPTION_CLOSEST);
            if(b==null)throw new IOException("Не удалось прочитать кадр");
            if(b.getWidth()>1440||b.getHeight()>1440){
                float k=1440f/Math.max(b.getWidth(),b.getHeight());
                Bitmap small=Bitmap.createScaledBitmap(b,Math.max(1,Math.round(k*b.getWidth())),Math.max(1,Math.round(k*b.getHeight())),true);
                if(b!=small)b.recycle();return small;
            }
            return b;
        }finally{r.release();}
    }
    static void freeze(Folio f,int index,int local)throws Exception{
        JSONObject old=f.clips().getJSONObject(index);
        int at=source(old,local);
        split(f,index,local);
        Bitmap b=frame(f.file(old.getString("src")),at);
        try{
            JSONObject still=photo(CanvasLab.raster(f,b),2000);
            JSONObject left=f.clips().getJSONObject(index);
            for(String prop:new String[]{"turn","mirror","fill","effect","light","contrast","sat"})
                if(old.has(prop))set(still,prop,old.get(prop));
            set(still,"z0",left.optInt("z1",100));set(still,"z1",left.optInt("z1",100));
            set(still,"in",0);
            replace(f,index,left,still);
        }finally{b.recycle();}
    }
    static JSONArray titles(Folio f){
        JSONArray list=f.doc.optJSONArray("titles");
        return list==null?new JSONArray():list;
    }
    static JSONObject title(String text,int start,int end){
        return obj("text",text,"at",start,"to",end,"style",0,"y",82,"size",6);
    }
    static void addTitle(Folio f,JSONObject cue)throws Exception{
        JSONArray entries=titles(f);
        if(entries.length()>=MAX_TITLES)throw new IOException("До 60 подписей на проект");
        entries.put(cue);set(f.doc,"titles",entries);
    }
    private static final Pattern RANGE=Pattern.compile("(\\d{1,3}):([0-5]\\d):([0-5]\\d)[,.](\\d{3})\\s*-->\\s*(\\d{1,3}):([0-5]\\d):([0-5]\\d)[,.](\\d{3})");
    private static long parse(Matcher m,int i){
        return ((Long.parseLong(m.group(i))*60+Long.parseLong(m.group(i+1)))*60+
            Long.parseLong(m.group(i+2)))*1000+Long.parseLong(m.group(i+3));
    }
    static int importSrt(Folio f,InputStream in)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        if(in==null)throw new IOException("Нет доступа к субтитрам");
        Base.copy(in,out,128*1024);
        String doc;
        try{
            doc=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(out.toByteArray()))
                .toString().replace("\r\n","\n").replace('\r','\n');
        }catch(java.nio.charset.CharacterCodingException invalid){
            throw new IOException("Сохраните субтитры в UTF-8",invalid);
        }
        if(doc.startsWith("\ufeff"))doc=doc.substring(1);
        doc=doc.trim();
        List<JSONObject> cues=new ArrayList<>();
        int limit=ms(f);
        for(String block:doc.split("\\n[ \\t]*\\n+")){
            String[] lines=block.replaceFirst("^\\d+\\s*\\n","").split("\n",2);
            Matcher m=RANGE.matcher(lines[0].trim());
            if(lines.length!=2||!m.matches()||lines[1].trim().isEmpty()||lines[1].length()>180)
                throw new IOException("Проверьте формат SRT (UTF-8) и длину строк до 180 знаков");
            long from=parse(m,1),to=parse(m,5);
            if(from>=to||to>limit)throw new IOException("Проверьте время субтитров и длину ролика");
            if(cues.size()>=MAX_TITLES)throw new IOException("Допустимо до 60 подписей");
            cues.add(title(lines[1].trim(),(int)from,(int)to));
        }
        if(cues.size()+titles(f).length()>MAX_TITLES)throw new IOException("Допустимо до 60 подписей");
        for(JSONObject cue:cues)addTitle(f,cue);
        return cues.size();
    }
    static String stamp(int t){
        return String.format(Locale.ROOT,"%02d:%02d:%02d,%03d",t/3600000,t/60000%60,t/1000%60,t%1000);
    }
    static void writeSrt(Folio f,File file)throws Exception{
        ArrayList<JSONObject> sorted=new ArrayList<>();
        JSONArray cues=titles(f);
        for(int i=0;i<cues.length();i++)sorted.add(cues.getJSONObject(i));
        sorted.sort(Comparator.comparingInt(c->c.optInt("at")));
        if(sorted.isEmpty())throw new IOException("Добавьте текст на дорожку");
        int limit=ms(f);
        for(JSONObject cue:sorted)if(cue.getInt("to")>limit)throw new IOException("Подпись выходит за конец видео");
        try(Writer w=new OutputStreamWriter(new FileOutputStream(file),StandardCharsets.UTF_8)){
            int n=0;
            for(JSONObject cue:sorted){
                w.write(++n+"\n"+stamp(cue.getInt("at"))+" --> "+stamp(cue.getInt("to"))+"\n"+
                    cue.getString("text").replaceAll("\\n\\s*\\n","\n")+"\n\n");
            }
        }
    }
    static void validate(JSONObject d)throws Exception{
        int fps=d.optInt("rate",30);
        Restore.range(d,"rate",24,60);
        boolean ok=false;for(int v:FPS)ok|=fps==v;
        Restore.check(ok);
        Restore.range(d,"quality",0,2);Restore.range(d,"key",0,KEY.length-1);
        Restore.range(d,"keyStrength",1,80);Restore.range(d,"pipSize",10,100);
        Restore.range(d,"opacity",0,100);Restore.range(d,"audioTrim",0,7200000);
        Restore.range(d,"audioDuration",200,7200000);Restore.range(d,"pipDuration",200,7200000);
        Restore.range(d,"pipLength",100,7200000);
        Restore.range(d,"musicFade",0,5000);
        if(d.has("titles")){
            JSONArray captions=d.getJSONArray("titles");
            Restore.check(captions.length()<=MAX_TITLES);
            for(int i=0;i<captions.length();i++){
                JSONObject c=captions.getJSONObject(i);
                Restore.range(c,"at",0,720000000);Restore.range(c,"to",1,720000000);
                Restore.check(c.getInt("at")<c.getInt("to")&&!c.getString("text").trim().isEmpty()&&c.getString("text").length()<=180);
                Restore.range(c,"size",3,13);Restore.range(c,"style",0,STYLES.length-1);Restore.range(c,"y",0,100);
                Restore.range(c,"font",0,2);
            }
        }
        for(int i=0;i<d.getJSONArray("clips").length();i++){
            JSONObject c=d.getJSONArray("clips").getJSONObject(i);
            Restore.range(c,"turn",0,3);Restore.range(c,"fill",0,FILL.length-1);
            Restore.range(c,"in",0,TRANS.length-1);Restore.range(c,"gain",0,200);
            for(String k:new String[]{"inFade","outFade"})Restore.range(c,k,0,5000);
            Restore.range(c,"light",-80,80);
            for(String k:new String[]{"sat","contrast"})Restore.range(c,k,0,200);
            for(String k:new String[]{"z0","z1"})Restore.range(c,k,100,300);
            for(String k:new String[]{"panX","panY"})Restore.range(c,k,0,100);
            if(c.optBoolean("still"))Restore.check(!c.optBoolean("sound")&&!c.optBoolean("reverse")&&c.optInt("duration")<=30000&&c.optInt("speed",100)==100);
            if(c.optBoolean("reverse"))Restore.check(c.getInt("end")-c.getInt("start")<=8000);
        }
    }
}
