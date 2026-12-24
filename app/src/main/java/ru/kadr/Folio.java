package ru.kadr;

import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** A revision references immutable, private assets. Only a completed edit moves the cursor. */
final class Folio {
    static final int PHOTO=0, MOVIE=1, ART=2, DESIGN=3, ANIM=4, AI=5, PROJECTS=6;
    static final String[] TITLES={"Фоторедактор","Видеоредактор","Художник","Дизайнер","Анимация","ИИ-студия","Мои проекты"};
    static final int MAX_FRAMES=90, MAX_LAYERS=16;
    final File dir;
    final AtomicFile index;
    JSONObject doc;
    private JSONArray revisions;
    private int pos;

    static JSONObject obj(Object... fields){
        JSONObject j=new JSONObject();
        for(int i=0;i<fields.length;i+=2)set(j,(String)fields[i],fields[i+1]);
        return j;
    }
    static void set(JSONObject j,String key,Object value){
        try{j.put(key,value);}catch(JSONException e){throw new IllegalArgumentException(e);}
    }
    static JSONObject copy(JSONObject o){
        try{return new JSONObject(o.toString());}catch(JSONException e){throw new IllegalArgumentException(e);}
    }
    static JSONObject blank(){
        return obj("layers",new JSONArray().put(obj("name","Слой 1")),"selected",0);
    }
    static JSONObject initial(int kind,String name){
        return obj("type",kind,"name",name,"w",960,"h",960,"frame",0,"fps",8,
            "paper",kind==PHOTO?0:0xffffffff,"frames",new JSONArray().put(blank()),
            "clips",new JSONArray(),"transition",0,"volume",100,"mix",65);
    }
    Folio(File dir){
        this.dir=dir;
        this.index=new AtomicFile(new File(dir,"state.json"));
    }
    static Folio create(File root,int type,String name)throws Exception{
        File dir=new File(root,UUID.randomUUID().toString());
        if(!dir.mkdirs())throw new IOException("Нет места для проекта");
        Folio f=new Folio(dir);
        f.pos=-1;f.revisions=new JSONArray();
        f.doc=initial(type,name);
        f.save("Новый проект");
        return f;
    }
    static Folio load(File directory)throws Exception{
        Folio p=new Folio(directory);
        JSONObject data=new JSONObject(new String(p.index.readFully(),StandardCharsets.UTF_8));
        p.revisions=data.getJSONArray("history");p.pos=data.getInt("cursor");
        p.restore();
        return p;
    }
    private void restore()throws Exception{
        doc=copy(revisions.getJSONObject(pos).getJSONObject("doc"));
    }
    int kind(){return doc.optInt("type");}
    int w(){return doc.optInt("w");}
    int h(){return doc.optInt("h");}
    JSONArray frames(){return doc.optJSONArray("frames");}
    JSONObject frame(){return frames().optJSONObject(doc.optInt("frame"));}
    JSONArray layers(){return frame().optJSONArray("layers");}
    int selected(){return frame().optInt("selected");}
    JSONObject layer(){return layers().optJSONObject(selected());}
    JSONArray clips(){return doc.optJSONArray("clips");}
    void add(JSONObject layer)throws IOException{
        if(layers().length()>=MAX_LAYERS)throw new IOException("В кадре уже 16 слоёв");
        layers().put(layer);set(frame(),"selected",layers().length()-1);
    }
    File file(String name)throws IOException{
        if(!name.matches("[0-9a-f-]{36}\\.(png|mp4|audio)"))throw new IOException("Неверный путь ресурса");
        return new File(dir,name);
    }
    File asset(String ext)throws IOException{return file(UUID.randomUUID()+"."+ext);}
    private static Set<String> assets(String state){
        Set<String> names=new LinkedHashSet<>();
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("[0-9a-f-]{36}[.](?:png|mp4|audio)").matcher(state);
        while(m.find())names.add(m.group());
        return names;
    }
    private void write(JSONArray next,int cursor)throws Exception{
        String state=obj("history",next,"cursor",cursor).toString();
        byte[] bytes=state.getBytes(StandardCharsets.UTF_8);
        // Reserve memory for rendering and keep our own ZIPs within the restore limit.
        while(bytes.length>6*1024*1024&&cursor>0&&cursor==next.length()-1){
            next.remove(0);cursor--;
            state=obj("history",next,"cursor",cursor).toString();
            bytes=state.getBytes(StandardCharsets.UTF_8);
        }
        if(bytes.length>6*1024*1024)throw new IOException("Слишком сложный проект");
        Set<String> live=assets(state);
        FileOutputStream out=index.startWrite();
        try{
            out.write(bytes);
            index.finishWrite(out);
        }catch(IOException e){index.failWrite(out);throw e;}
        revisions=next;pos=cursor;
        // Remove only generated assets that are no longer reachable from any undo/redo step.
        File[] list=dir.listFiles();
        if(list!=null)for(File f:list){
            String n=f.getName();
            if(n.matches("[0-9a-f-]{36}\\.(png|mp4|audio)")&&!live.contains(n))f.delete();
        }
    }
    void save(String label)throws Exception{
        JSONArray next=new JSONArray();
        for(int i=Math.max(0,pos-23);i<=pos;i++)next.put(revisions.get(i));
        next.put(obj("label",label,"time",System.currentTimeMillis(),"doc",copy(doc)));
        write(next,next.length()-1);
    }
    android.graphics.Bitmap renderAt(int cursor)throws Exception{
        JSONObject previous=doc;
        try{doc=revisions.getJSONObject(cursor).getJSONObject("doc");return CanvasLab.render(this,doc.optInt("frame"));}
        finally{doc=previous;}
    }
    int position(){return pos;}
    String[] entries(){
        String[] rows=new String[revisions.length()];
        for(int i=0;i<rows.length;i++)
            rows[i]=(i==pos?"✓  ":"")+(i+1)+"   "+revisions.optJSONObject(i).optString("label");
        return rows;
    }
    void seek(int cursor)throws Exception{
        if(cursor<0||cursor>=revisions.length())throw new IOException("Нет других версий");
        write(revisions,cursor);restore();
    }
    void archive(File target)throws Exception{
        String state=new String(index.readFully(),StandardCharsets.UTF_8);
        try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(target)))){
            z.setLevel(1);
            z.putNextEntry(new ZipEntry("state.json"));z.write(state.getBytes(StandardCharsets.UTF_8));z.closeEntry();
            Set<String> added=new HashSet<>();
            java.util.regex.Matcher m=java.util.regex.Pattern.compile("\"(?:src|audio|pip)\":\"([0-9a-f-]{36}\\.(?:png|mp4|audio))\"").matcher(state);
            while(m.find()){
                String n=m.group(1);if(!added.add(n))continue;
                z.putNextEntry(new ZipEntry(n));
                try(InputStream in=new FileInputStream(file(n))){Base.copy(in,z,Long.MAX_VALUE);}
                z.closeEntry();
            }
        }
    }
    static void erase(File dir){
        File[] list=dir.listFiles();
        if(list!=null)for(File f:list)if(f.isFile())f.delete();
        dir.delete();
    }
}
