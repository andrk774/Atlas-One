package ru.kadr;
import android.graphics.BitmapFactory;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;
import org.json.*;
import static ru.kadr.Folio.*;

/** Restore a complete studio ZIP into a fresh folder; never overwrite a local project. */
final class Restore {
    static void check(boolean condition)throws IOException{
        if(!condition)throw new IOException("Архив проекта повреждён или несовместим");
    }
    static void range(JSONObject o,String key,int min,int max)throws Exception{
        if(o.has(key)){
            Object value=o.get(key);
            check(value instanceof Number&&o.getDouble(key)==o.getLong(key)&&o.getLong(key)>=min&&o.getLong(key)<=max);
        }
    }
    static void resource(Folio f,Set<String> required,String name,String ext)throws Exception{
        f.file(name);check(name.endsWith("."+ext));required.add(name);
    }
    static void validate(Folio f,JSONObject d,int kind,Set<String> required)throws Exception{
        check(d.getInt("type")==kind&&kind>=PHOTO&&kind<=ANIM&&d.getString("name").length()<=180);
        check(d.has("w")&&d.has("h")&&d.has("fps"));
        range(d,"w",2,1440);range(d,"h",2,1440);range(d,"fps",1,30);
        JSONArray frames=d.getJSONArray("frames");
        check(frames.length()>0&&frames.length()<=MAX_FRAMES);range(d,"frame",0,frames.length()-1);
        for(int i=0;i<frames.length();i++){
            JSONObject frame=frames.getJSONObject(i);
            JSONArray layers=frame.getJSONArray("layers");
            check(layers.length()>0&&layers.length()<=MAX_LAYERS);range(frame,"selected",0,layers.length()-1);
            for(int j=0;j<layers.length();j++){
                JSONObject l=layers.getJSONObject(j);
                check(l.optString("text").length()<=180&&l.getString("name").length()<=180);
                range(l,"warm",-100,100);range(l,"tone",-100,100);range(l,"scale",1,300);range(l,"alpha",0,100);range(l,"size",1,100);range(l,"width",1,100);
                range(l,"height",1,100);range(l,"filter",0,CanvasLab.FILTERS.length-1);
                if(l.has("src"))resource(f,required,l.getString("src"),"png");
            }
        }
        range(d,"transition",0,Montage.TRANS.length-1);range(d,"ratio",0,Montage.RATIOS.length-1);range(d,"corner",0,3);
        range(d,"volume",0,150);range(d,"mix",0,150);range(d,"audioAt",0,720000000);range(d,"pipAt",0,720000000);
        if(d.has("audio"))resource(f,required,d.getString("audio"),"audio");
        if(d.has("pip"))resource(f,required,d.getString("pip"),d.optBoolean("pipStill")?"png":"mp4");
        JSONArray clips=d.getJSONArray("clips");
        check(clips.length()<=CutPlan.MAX);
        CutPlan.validate(d);
        for(int i=0;i<clips.length();i++){
            JSONObject clip=clips.getJSONObject(i);
            check(clip.has("start")&&clip.has("duration")&&clip.has("end"));
            range(clip,"speed",25,400);range(clip,"effect",0,Montage.FILTERS.length-1);
            range(clip,"start",0,7200000);range(clip,"duration",200,7200000);
            range(clip,"end",200,clip.getInt("duration"));
            check(clip.getInt("end")>=clip.getInt("start")+200);
            resource(f,required,clip.getString("src"),clip.optBoolean("still")?"png":"mp4");
        }
    }
    static Folio unzip(File root,InputStream raw)throws Exception{
        if(raw==null)throw new IOException("Нет доступа к архиву");
        File temp=new File(root,"restore-"+UUID.randomUUID());
        Folio out=new Folio(temp);
        if(!temp.mkdirs())throw new IOException("Папка недоступна");
        boolean done=false;
        try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(raw))){
            ZipEntry e=zip.getNextEntry();
            check(e!=null&&e.getName().equals("state.json"));
            ByteArrayOutputStream header=new ByteArrayOutputStream();
            Base.copy(zip,header,6L<<20);
            JSONObject state=new JSONObject(header.toString("UTF-8"));
            JSONArray history=state.getJSONArray("history");
            check(history.length()>0&&history.length()<=25);
            int kind=history.getJSONObject(0).getJSONObject("doc").getInt("type");
            check(state.getInt("cursor")>=0&&state.getInt("cursor")<history.length());
            Set<String> pending=new HashSet<>();
            for(int i=0;i<history.length();i++){
                JSONObject revision=history.getJSONObject(i);
                check(revision.getString("label").length()<=200);
                validate(out,revision.getJSONObject("doc"),kind,pending);
            }
            long available=temp.getUsableSpace()-(32L<<20);
            while((e=zip.getNextEntry())!=null){
                String name=e.getName();
                check(pending.remove(name));
                File asset=out.file(name);
                try(FileOutputStream dest=new FileOutputStream(asset)){
                    long size=Base.copy(zip,dest,Math.min(available,name.endsWith(".png")?10L<<20:2L<<30));
                    check(size>0);available-=size;
                }
                if(name.endsWith(".png")){
                    BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
                    BitmapFactory.decodeFile(asset.getPath(),opt);
                    check("image/png".equals(opt.outMimeType)&&opt.outWidth>0&&opt.outWidth<=1440&&opt.outHeight>0&&opt.outHeight<=1440);
                }
            }
            check(pending.isEmpty());
            try(FileOutputStream file=new FileOutputStream(out.index.getBaseFile())){
                file.write(state.toString().getBytes(StandardCharsets.UTF_8));
            }
            File dir=new File(root,UUID.randomUUID().toString());
            check(temp.renameTo(dir));done=true;
            return Folio.load(dir);
        }catch(JSONException|StackOverflowError bad){throw new IOException("Некорректное описание проекта");}
        finally{if(!done)Folio.erase(temp);}
    }
}
