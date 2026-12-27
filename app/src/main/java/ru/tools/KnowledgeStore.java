package ru.tools;

import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import java.util.*;
import org.json.*;
import static ru.tools.AiMemory.*;
import static ru.tools.AiNet.require;

/** Text snapshots belong to this installation. Big archives stay with their document provider. */
final class KnowledgeStore extends SQLiteOpenHelper {
    static final int MAX_TEXT=160000,MAX_ROWS=300;
    static final class Doc {
        final String id,type,title,body,source;
        final long size;
        int position;
        Doc(String id,String type,String title,String body,String source,long size){
            this.id=id;this.type=type;this.title=title;this.body=body;this.source=source;this.size=size;
        }
        static Doc text(String type,String title,String body,String source){
            return new Doc(UUID.randomUUID().toString(),type,title,body,source,bytes(body).length);
        }
        boolean portable(){return type.equals("note")||type.equals("article")||type.equals("med")||type.equals("wiki");}
        JSONObject pack()throws Exception{
            require(portable(),"Для передачи выберите текстовую запись");
            return new JSONObject().put("format",1).put("title",title).put("text",body)
                .put("source",source.startsWith("https://")?source:"");
        }
        static Doc unpack(JSONObject j)throws Exception{
            String title=j.getString("title"),body=j.getString("text"),source=j.optString("source");
            require(j.getInt("format")==1&&title.length()<=240&&!title.trim().isEmpty()&&body.length()<=MAX_TEXT&&
                !body.trim().isEmpty()&&source.length()<=2048,"Неверная запись обмена");
            return text("note",title,body,source.startsWith("https://")?source:"");
        }
    }
    KnowledgeStore(Context c){super(c.getApplicationContext(),"atlas-knowledge-43.db",null,1);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE docs(id TEXT PRIMARY KEY,kind TEXT,title TEXT,body TEXT,source TEXT,bytes INTEGER,pos INTEGER,updated INTEGER)");
        db.execSQL("CREATE VIRTUAL TABLE words USING fts4(terms)");
        db.execSQL("CREATE TRIGGER drop_terms AFTER DELETE ON docs BEGIN DELETE FROM words WHERE docid=old.rowid; END");
    }
    public void onUpgrade(SQLiteDatabase db,int old,int n){throw new IllegalStateException();}
    static Doc read(Cursor c){
        Doc d=new Doc(c.getString(0),c.getString(1),c.getString(2),c.getString(3),c.getString(4),c.getLong(5));
        d.position=c.getInt(6);return d;
    }
    Doc get(String id){
        try(Cursor c=getReadableDatabase().rawQuery("SELECT * FROM docs WHERE id=?",new String[]{id})){return c.moveToFirst()?read(c):null;}
    }
    List<Doc> list(){
        List<Doc> result=new ArrayList<>();
        try(Cursor c=getReadableDatabase().rawQuery("SELECT id,kind,title,'',source,bytes,pos FROM docs ORDER BY updated DESC,rowid DESC",null)){
            while(c.moveToNext())result.add(read(c));
        }
        return result;
    }
    void put(Doc d)throws Exception{
        require(d.title.length()<=240&&!d.title.trim().isEmpty()&&d.body.length()<=MAX_TEXT&&d.source.length()<=4096,"Проверьте название или длину материала");
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            Doc old=get(d.id);
            if(old==null)require(DatabaseUtils.queryNumEntries(db,"docs")<MAX_ROWS,"Освободите место в библиотеке");
            if(old!=null)delete(d.id);
            db.execSQL("INSERT INTO docs VALUES(?,?,?,?,?,?,?,?)",new Object[]{
                d.id,d.type,d.title,d.body,d.source,d.size,old==null?d.position:old.position,System.currentTimeMillis()});
            index(db,d);
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    // A repeat sync adds only new snapshots. Never replace a local entry with a remote ID.
    int merge(List<Doc> batch)throws Exception{
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        int added=0;
        try{
            for(Doc d:batch){
                require(d.portable(),"Недопустимый вид записи");
                try(Cursor c=db.rawQuery("SELECT 1 FROM docs WHERE title=? AND body=? AND source=? LIMIT 1",
                        new String[]{d.title,d.body,d.source})){
                    if(c.moveToFirst())continue;
                }
                put(Doc.text("note",d.title,d.body,d.source));added++;
            }
            db.setTransactionSuccessful();return added;
        }finally{db.endTransaction();}
    }
    boolean refresh(Doc before,String text)throws Exception{
        require(!text.trim().isEmpty()&&text.length()<=MAX_TEXT,"Некорректное обновление");
        ContentValues v=new ContentValues();v.put("body",text);v.put("bytes",bytes(text).length);v.put("updated",System.currentTimeMillis());
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{
            if(db.update("docs",v,"id=? AND kind='wiki' AND body=?",new String[]{before.id,before.body})!=1)return false;
            index(db,new Doc(before.id,before.type,before.title,text,before.source,bytes(text).length));
            db.setTransactionSuccessful();return true;
        }finally{db.endTransaction();}
    }
    void mark(String id,int pos){getWritableDatabase().execSQL("UPDATE docs SET pos=? WHERE id=?",new Object[]{pos,id});}
    void delete(String id){getWritableDatabase().delete("docs","id=?",new String[]{id});}
    static class Hit {
        private static final java.util.regex.Pattern WORD=java.util.regex.Pattern.compile("[\\p{L}\\p{N}]+");
        final String id,title,excerpt;final double score;
        Hit(Doc d,String str,double s){id=d.id;title=d.title;excerpt=str;score=s;}
        String preview(Map<String,Integer> words){
            if(excerpt.isEmpty())return "Совпадение в названии файла";
            int start=0;
            java.util.regex.Matcher m=WORD.matcher(excerpt);
            while(m.find())if(words.containsKey(m.group().toLowerCase(Locale.ROOT).replace('ё','е'))){
                if(m.end()>178)start=Math.max(0,m.start()-58);
                break;
            }
            if(start>0&&Character.isLowSurrogate(excerpt.charAt(start)))start--;
            int end=Math.min(excerpt.length(),start+178);
            if(Character.isHighSurrogate(excerpt.charAt(end-1)))end--;
            return (start>0?"…":"")+excerpt.substring(start,end)+(end<excerpt.length()?"…":"");
        }
    }
    // Sparse term vectors with cosine similarity, scored one document at a time.
    static Map<String,Integer> vector(String s){
        Map<String,Integer> v=new HashMap<>();
        String lower=s.toLowerCase(Locale.ROOT).replace('ё','е');
        for(String term:lower.split("[^\\p{L}\\p{N}]+")){
            if(term.length()<2||term.length()>72)continue;
            v.put(term,v.getOrDefault(term,0)+1);
        }
        return v;
    }
    static double length(Map<String,Integer> v){
        double norm=0;for(int n:v.values())norm+=(double)n*n;return Math.sqrt(norm);
    }
    static String plain(Doc d){
        if(!d.type.equals("course"))return d.body;
        StringBuilder out=new StringBuilder();
        try{
            JSONArray rows=new JSONObject(d.body).getJSONArray("lessons");
            for(int i=0;i<rows.length();i++){
                JSONObject lesson=rows.getJSONObject(i);
                out.append(lesson.getString("title")).append("\n").append(lesson.getString("text")).append("\n\n");
            }
        }catch(JSONException invalid){return "";}
        return out.toString().trim();
    }
    static void index(SQLiteDatabase db,Doc d){
        String words=String.join(" ",vector(d.title+" "+plain(d)).keySet());
        db.execSQL("DELETE FROM words WHERE docid=(SELECT rowid FROM docs WHERE id=?)",new Object[]{d.id});
        db.execSQL("INSERT INTO words(docid,terms) SELECT rowid,? FROM docs WHERE id=?",new Object[]{words,d.id});
    }
    static Hit best(Doc d,Map<String,Integer> query){
        double qlen=length(query);Hit best=null;
        String s=plain(d);
        for(int i=0;i<Math.max(1,s.length());i+=620){
            String part=s.substring(i,Math.min(i+760,s.length()));
            Map<String,Integer> v=vector(part);
            double dot=0;for(Map.Entry<String,Integer> t:query.entrySet())dot+=(double)t.getValue()*v.getOrDefault(t.getKey(),0);
            if(dot>0){double value=dot/(qlen*length(v));if(best==null||best.score<value)best=new Hit(d,part,value);}
            if(i+760>=s.length())break;
        }
        Map<String,Integer> name=vector(d.title);
        double titleScore=0;
        for(String term:query.keySet())if(name.containsKey(term))titleScore+=0.55/query.size();
        if(titleScore>0)return new Hit(d,best==null?AiMemory.clip(s,760):best.excerpt,titleScore+(best==null?0:best.score));
        return best;
    }
    List<Hit> search(String q)throws Exception{
        require(q.length()<=600,"Сократите запрос");
        Map<String,Integer> words=vector(q);require(!words.isEmpty(),"Введите слово длиной от двух символов");
        List<Hit> hits=new ArrayList<>();
        List<String> terms=new ArrayList<>();
        for(String term:words.keySet())terms.add("\""+term+"\"");
        require(terms.size()<=64,"Оставьте до 64 разных слов");
        try(Cursor c=getReadableDatabase().rawQuery("SELECT docs.* FROM docs JOIN words ON docs.rowid=words.docid WHERE words MATCH ? ORDER BY updated DESC",new String[]{String.join(" OR ",terms)})){
            while(c.moveToNext()){
                Hit h=best(read(c),words);if(h!=null)hits.add(h);
            }
        }
        hits.sort((a,b)->Double.compare(b.score,a.score));return hits;
    }
    static String context(List<Hit> hits){
        StringBuilder s=new StringBuilder();
        int used=0;
        for(int i=0;i<hits.size()&&used<4;i++){
            Hit hit=hits.get(i);
            if(hit.excerpt.trim().isEmpty())continue;
            used++;
            s.append("[").append(i+1).append("] ").append(hit.title).append("\n").append(hit.excerpt).append("\n\n");
        }
        return s.toString();
    }
    static String benchmark()throws Exception{
        byte[] data=new byte[1024*1024];new Random(43).nextBytes(data);
        java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
        long start=System.nanoTime();for(int i=0;i<16;i++)md.update(data);byte[] hash=md.digest();
        long elapsed=System.nanoTime()-start;
        Doc d=Doc.text("note","Полярная звезда",String.join(" ",Collections.nCopies(38,"Север находится над горизонтом.")),"");
        Map<String,Integer> words=vector("север");int count=0;start=System.nanoTime();
        for(int i=0;i<100;i++)if(best(d,words)!=null)count++;
        double millis=(System.nanoTime()-start)/1e6;
        return String.format(Locale.getDefault(),"SHA-256 · 16 МиБ за %.1f мс\nСкорость · %.1f МиБ/с\nКонтроль · %02x%02x%02x%02x\n\nВекторный поиск · %d из 100 за %.1f мс\nЛимит памяти приложения · %d МиБ",
            elapsed/1e6,16e9/Math.max(1,elapsed),hash[0],hash[1],hash[2],hash[3],count,millis,Runtime.getRuntime().maxMemory()/1048576);
    }
}
