package ru.fraza;

import android.app.Activity;
import android.content.SharedPreferences;
import android.net.Uri;
import java.util.*;
import org.json.JSONArray;

/** Preserve source positions and review scheduling. Never overwrite a user's existing card. */
public final class CardBridge46 {
    private static String identity(String s){return s.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");}
    public static boolean save(Activity a,String text,String translation,String uri,long ms,
                                           String book,int paragraph,int chapter,String from,String to){
        return save(a,text,translation,uri,ms,book,paragraph,chapter,from,to,"");
    }
    public static synchronized boolean save(Activity a,String text,String translation,String uri,long ms,
                                           String book,int paragraph,int chapter,String from,String to,String note){
        SharedPreferences p=ru.atlas.one.LocalUsers.prefs(a,"data.fraza");
        String src=text.trim(),dst=translation.trim();
        if(src.isEmpty()||dst.isEmpty())return false;
        String n=identity(src),m=identity(dst),pair=from+" → "+to;
        for(Map.Entry<String,?> e:p.getAll().entrySet()){
            if(!e.getKey().startsWith("card")||!(e.getValue() instanceof String))continue;
            try{
                JSONArray row=new JSONArray((String)e.getValue());
                if(n.equals(identity(row.optString(0)))&&m.equals(identity(row.optString(1)))
                        &&pair.equals(row.optString(9,pair)))return false;
            }catch(Exception ignored){}
        }
        String id="card"+System.currentTimeMillis()+"-"+UUID.randomUUID();
        JSONArray row=new JSONArray().put(src).put(dst).put(Math.max(ms,0)).put(uri).put(book)
                .put(paragraph).put(chapter).put("").put(note).put(pair);
        p.edit().putString(id,row.toString()).apply();
        String source=book.startsWith("content://")?book:uri;
        if(source.startsWith("content://"))SourceLinks.fingerprint(a,id,Uri.parse(source),row.toString());
        return true;
    }
}
