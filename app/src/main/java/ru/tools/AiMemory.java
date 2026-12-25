package ru.tools;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.security.keystore.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.regex.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import org.json.*;

final class AiMemory extends SQLiteOpenHelper {
    private static final String ALIAS="ru.atlas.one.memory.1";
    private final SecretKey injected;
    AiMemory(Context c){this(c,null);}
    AiMemory(Context c,SecretKey key){
        super(c.getApplicationContext(),"atlas_ai.db",null,1);
        injected=key;
    }
    public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE entries(uid TEXT PRIMARY KEY, time INTEGER NOT NULL, body BLOB NOT NULL)");
    }
    public void onUpgrade(SQLiteDatabase db,int old,int next){throw new IllegalStateException();}
    private SecretKey key() throws Exception {
        if(injected!=null)return injected;
        synchronized(AiMemory.class){
            KeyStore store=KeyStore.getInstance("AndroidKeyStore");
            store.load(null);
            if(store.containsAlias(ALIAS))return (SecretKey)store.getKey(ALIAS,null);
            KeyGenerator generator=KeyGenerator.getInstance("AES","AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setKeySize(256)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
            return generator.generateKey();
        }
    }
    static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
    static byte[] seal(SecretKey key,String aad,String payload)throws Exception{
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE,key);
        c.updateAAD(bytes(aad));
        byte[] iv=c.getIV(), enc=c.doFinal(bytes(payload));
        if(iv.length!=12)throw new GeneralSecurityException();
        byte[] result=Arrays.copyOf(iv,12+enc.length);
        System.arraycopy(enc,0,result,12,enc.length);
        return result;
    }
    static String open(SecretKey key,String aad,byte[] data)throws Exception{
        if(data.length<28)throw new GeneralSecurityException();
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,data,0,12));
        c.updateAAD(bytes(aad));
        return new String(c.doFinal(data,12,data.length-12),StandardCharsets.UTF_8);
    }
    static String clip(String s,int n){return s.length()>n?s.substring(0,n-1)+"…":s;}
    static String scrub(String text){
        return text.replaceAll("(?im)\\b(password|пароль|authorization|token|api[_-]?key|secret)\\s*[\"']?\\s*[:=]\\s*[^\\r\\n]*","$1 = [скрыто]")
            .replaceAll("(?i)\\b(?:sk-|ghp_|github_pat_|AIza|Bearer\\s+)[a-z0-9._-]{12,}","[скрыто]");
    }
    void purge(int days,long now){
        if(days>0)getWritableDatabase().delete("entries","time < ?",new String[]{Long.toString(now-days*86400000L)});
    }
    void forget(String id){
        getWritableDatabase().delete("entries",id==null?null:"uid=?",id==null?null:new String[]{id});
    }
    String save(String project,String category,String query,String answer,long when,int days)throws Exception{
        String id=UUID.randomUUID().toString();
        JSONObject doc=new JSONObject().put("project",scrub(clip(project,100))).put("category",category)
            .put("query",scrub(clip(query,8000))).put("result",scrub(clip(answer,18000)));
        ContentValues row=new ContentValues();
        row.put("uid",id);row.put("time",when);row.put("body",seal(key(),id+"/"+when,doc.toString()));
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try{
            purge(days,when);
            db.insertOrThrow("entries",null,row);
            db.execSQL("DELETE FROM entries WHERE rowid IN (SELECT rowid FROM entries ORDER BY time DESC,rowid DESC LIMIT -1 OFFSET 200)");
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        return id;
    }
    static class Note {
        final String id,project,category,query,result;
        final long time;
        final int score;
        Note(String uid,long t,JSONObject o,Set<String> terms)throws Exception{
            id=uid;time=t;project=o.getString("project");category=o.getString("category");
            query=o.getString("query");result=o.getString("result");
            score=3*matches(terms,project+" "+query)+matches(terms,category+" "+result);
        }
        String text(){return query+"\n\n"+result;}
    }
    List<Note> find(String text,String project,int days)throws Exception{
        purge(days,System.currentTimeMillis());
        Set<String> terms=words(text);
        List<Note> out=new ArrayList<>();
        SecretKey k=null;
        try(Cursor c=getReadableDatabase().rawQuery("SELECT uid,time,body FROM entries ORDER BY time DESC,rowid DESC",null)){
            while(c.moveToNext()){
                if(k==null)k=key();
                String id=c.getString(0);long t=c.getLong(1);
                Note note=new Note(id,t,new JSONObject(open(k,id+"/"+t,c.getBlob(2))),terms);
                if((project.isEmpty()||project.equalsIgnoreCase(note.project))&&(terms.isEmpty()||note.score>0))out.add(note);
            }
        }
        out.sort((a,b)->Integer.compare(b.score,a.score));
        return out;
    }
    static final String[][] GROUPS={
        {"ошиб","дефект","проблем","сбой","баг","bug","error","crash"},
        {"памят","memory","heap","ram","озу"},{"сайт","страниц","website","html","seo"},
        {"оптимиз","ускор","скорост","производит","performance","speed"},
        {"зависим","библиотек","dependency","dependencies","library"},
        {"провер","тест","test","аудит","audit"},{"сохран","резерв","бэкап","backup"},
        {"защит","безопас","приват","privacy","security"},{"документ","справк","docs","manual"}
    };
    static Set<String> words(String s){
        Set<String> out=new LinkedHashSet<>();
        Matcher m=Pattern.compile("[\\p{L}\\p{N}_+#]{2,}").matcher(s.toLowerCase(Locale.ROOT).replace('ё','е'));
        while(m.find()&&out.size()<1500){
            String w=m.group();
            out.add(w);
            for(String[] group:GROUPS)for(String prefix:group)if(w.startsWith(prefix)){out.add("~"+group[0]);break;}
        }
        return out;
    }
    static int matches(Set<String> terms,String doc){
        if(terms.isEmpty())return 0;
        Set<String> set=words(doc);
        int score=0;
        for(String w:terms)if(set.contains(w))score+=w.startsWith("~")?1:3;
        return score;
    }
    static String summary(String s){
        String[] lines=s.trim().split("(?<=[.!?])\\s+|\\n+",500);
        Map<String,Integer> freq=new HashMap<>();
        List<Set<String>> sets=new ArrayList<>();
        for(String line:lines){
            Set<String> set=words(line);
            sets.add(set);
            for(String w:set)if(w.length()>3)freq.put(w,1+freq.getOrDefault(w,0));
        }
        List<Integer> order=new ArrayList<>();
        double[] scores=new double[lines.length];
        for(int i=0;i<lines.length;i++){
            for(String w:sets.get(i))scores[i]+=freq.getOrDefault(w,0);
            scores[i]/=Math.sqrt(1+sets.get(i).size());
            if(!lines[i].trim().isEmpty())order.add(i);
        }
        order.sort((a,b)->Double.compare(scores[b],scores[a]));
        List<Integer> top=order.subList(0,Math.min(3,order.size()));
        Collections.sort(top);
        StringBuilder sb=new StringBuilder();
        for(int i:top)sb.append(clip(lines[i].trim(),320)).append('\n');
        return sb.toString().trim();
    }
}
