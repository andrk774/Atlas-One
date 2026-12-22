package ru.torrent;

import android.content.*;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/** Descriptors are private. The file manager only sees finished payloads. */
final class Jobs {
    final SharedPreferences prefs;
    final File requests, staging, downloads, receipts;
    Jobs(Context c){
        prefs=c.getSharedPreferences("bt.queue.v1",0);
        File base=c.getFilesDir();
        requests=new File(base,"bt-requests");receipts=new File(base,"bt-export");
        staging=new File(base,"bt-stage");
        downloads=new File(base,"local/Torrents");
    }
    static boolean valid(String id){return id!=null&&id.matches("[a-f0-9]{40}([a-f0-9]{24})?");}
    static File child(File dir,String name)throws IOException{
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Не удалось создать папку");
        File f=new File(dir,name);
        if(Files.isSymbolicLink(dir.toPath())||!new File(dir.getCanonicalFile(),name).equals(f.getCanonicalFile())||!dir.equals(f.getParentFile())||name.contains("/")||Files.isSymbolicLink(f.toPath()))
            throw new IOException("Недопустимый путь");
        return f;
    }
    static byte[] read(InputStream in)throws IOException{
        if(in==null)throw new IOException("Не удалось открыть файл");
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[32768];
        int n;while((n=in.read(b))!=-1){
            if(out.size()+n>Engine.MAX_META)throw new IOException("Файл .torrent больше 8 МБ");
            out.write(b,0,n);
        }
        return out.toByteArray();
    }
    static final class Item {
        String id,name,note;long total,have,added;boolean done;
        final Map<String,String> renamed=new HashMap<>();
        String mask="",destination="",volume="";boolean seed,sequential,exported;
        boolean metadata,fromFeed,magnet;long cap;
        boolean needsCopy(){return done&&!exported&&!destination.isEmpty();}
        boolean eligible(){return metadata&&(!done||needsCopy());}
        Item(String raw)throws JSONException{
            JSONObject j=new JSONObject(raw);id=j.getString("id");name=j.getString("name");
            volume=j.optString("volume","");
            JSONObject names=j.optJSONObject("renamed");
            if(names!=null)for(Iterator<String> keys=names.keys();keys.hasNext();){
                String path=keys.next();renamed.put(path,names.getString(path));
            }
            total=j.getLong("total");have=j.getLong("have");note=j.getString("note");
            added=j.getLong("added");done=j.getBoolean("done");
            magnet=j.optBoolean("magnet");cap=j.optLong("cap");fromFeed=j.optBoolean("fromFeed",cap>0);mask=j.optString("mask");destination=j.optString("destination");seed=j.optBoolean("seed");
            sequential=j.optBoolean("sequential");exported=j.optBoolean("exported");metadata=j.optBoolean("metadata",!done);
        }
        Item(Engine.Meta m){id=m.id;name=m.name;metadata=true;note="Пауза";total=m.bytes;added=System.currentTimeMillis();}
        String json(){
            try{return new JSONObject().put("volume",volume).put("renamed",new JSONObject(renamed)).put("id",id).put("name",name).put("note",note).put("added",added)
                .put("magnet",magnet).put("fromFeed",fromFeed).put("cap",cap).put("mask",mask).put("destination",destination).put("seed",seed).put("sequential",sequential)
                .put("exported",exported).put("metadata",metadata).put("have",have).put("total",total).put("done",done).toString();}
            catch(JSONException err){throw new IllegalStateException(err);}
        }
    }
    Item get(String id){
        if(!valid(id))return null;
        try{Item s=new Item(prefs.getString(id,"{}"));return id.equals(s.id)?s:null;}
        catch(JSONException e){return null;}
    }
    List<Item> list(){
        List<Item> result=new ArrayList<>();
        for(String id:prefs.getAll().keySet()){
            Item s=get(id);if(s!=null)result.add(s);
        }
        result.sort((a,b)->Long.compare(b.added,a.added));return result;
    }
    void save(Item item){prefs.edit().putString(item.id,item.json()).apply();}
    void add(Engine.Meta meta,String link,byte[] data)throws IOException{
        add(meta,link,data,new Item(meta));
    }
    private static final Object LOCK=new Object();
    void add(Engine.Meta meta,String link,byte[] data,Item item)throws IOException{
        synchronized(LOCK){insert(meta,link,data,item);}
    }
    private void insert(Engine.Meta meta,String link,byte[] data,Item item)throws IOException{
        item.magnet=link!=null;
        if(get(meta.id)!=null)throw new IOException("Эта раздача уже в списке");
        if(!valid(meta.id))throw new IOException("Неверный идентификатор");
        File finalDir=child(downloads,meta.id);
        if(finalDir.exists())throw new IOException("Эта раздача уже есть в папке Torrents");
        if(item.total>0)Engine.space(downloads,item.total,0);
        AtomicFile f=new AtomicFile(child(requests,meta.id));
        FileOutputStream out=f.startWrite();
        try{
            out.write(link==null?data:link.getBytes(StandardCharsets.UTF_8));f.finishWrite(out);
        }catch(IOException e){f.failWrite(out);throw e;}
        if(!prefs.edit().putString(item.id,item.json()).commit())throw new IOException("Нет места для задания");
    }
    Engine.Meta open(Item item)throws IOException{
        if(!valid(item.id))throw new IOException("Ошибка задания");
        try(InputStream in=new AtomicFile(child(requests,item.id)).openRead()){
            byte[] b=read(in);
            Engine.Meta m=b.length>0&&b[0]=='m'?Engine.parse(new String(b,StandardCharsets.UTF_8),null):Engine.parse(null,b);
            if(!item.id.equals(m.id))throw new IOException("Раздача изменилась");
            return m;
        }
    }
    void complete(Item item)throws IOException{
        File from=child(staging,item.id),to=child(downloads,item.id);
        if(!from.isDirectory()||to.exists()||!from.renameTo(to))throw new IOException("Не удалось переместить в Torrents. Проверьте папку.");
        item.done=true;item.have=item.total;item.note=item.destination.isEmpty()?"Готово":"Загружено • копия пока не проверена";save(item);
        // Retain the descriptor for explicitly requested seeding. Forget removes it.
    }
    static void purge(File f)throws IOException{
        if(!Files.isSymbolicLink(f.toPath())&&f.isDirectory()){
            File[] children=f.listFiles();if(children==null)throw new IOException("Папка недоступна");
            for(File x:children)purge(x);
        }
        Files.deleteIfExists(f.toPath());
    }
    void forget(String id)throws IOException{forget(id,false);}
    void forget(String id,boolean clean)throws IOException{
        synchronized(LOCK){
        if(!valid(id)||Transfer.owns(id))throw new IOException("Сначала остановите загрузку");
        Item item=get(id);
        if(item==null)return;
        // The only owned data is the private per-hash directory. Never follow
        // links, walk an export tree or delete a shared user destination.
        if(clean&&item.done&&item.volume.isEmpty()){
            File own=child(downloads,id);
            for(Item other:list())if(!id.equals(other.id)){
                File sibling=new File(downloads,other.id);
                if(sibling.getCanonicalFile().toPath().startsWith(own.getCanonicalFile().toPath()))
                    throw new IOException("Папка используется ещё одной задачей. Уберите только запись");
            }
            purge(own);
        }
        purge(child(staging,id));purge(child(receipts,id));
        new AtomicFile(child(requests,id)).delete();
        prefs.edit().remove(id).apply();
        }
    }
}
