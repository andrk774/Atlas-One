package ru.fraza.translate;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import ru.atlas.one.LocalUsers;

/** Explicit, profile-local sentence pairs. Unlike glossary terms these never match a substring. */
final class Corrections496 {
    static final int MAX=100;
    private static final int LIMIT=96000;
    private static final String KEY="corrections496";
    private Corrections496(){}

    private static boolean valid(String s,int limit){
        if(s==null||s.length()>limit||s.trim().isEmpty())return false;
        for(int i=0;i<s.length();i++){
            char ch=s.charAt(i);
            if(ch==0||Character.isLowSurrogate(ch))return false;
            if(Character.isHighSurrogate(ch)&&(++i==s.length()||!Character.isLowSurrogate(s.charAt(i))))return false;
        }
        return true;
    }
    private static JSONArray read(SharedPreferences p)throws JSONException{
        String json=p.getString(KEY,"[]");
        if(json.length()>LIMIT)throw new JSONException("Too long");
        JSONArray rows=new JSONArray(json);
        if(rows.length()>MAX)throw new JSONException("Too many rows");
        return rows;
    }
    private static boolean matches(JSONArray row,String from,String to){
        return row!=null&&row.length()==4&&from.equals(row.opt(0))&&to.equals(row.opt(1));
    }
    static Map<String,String> forPair(Context c,String from,String to){
        try{
            JSONArray rows=read(Engine46.prefs(c));
            Map<String,String> pairs=new HashMap<>();
            for(int i=0;i<rows.length();i++){
                JSONArray row=rows.optJSONArray(i);
                if(!matches(row,from,to)||!(row.opt(2) instanceof String)||!(row.opt(3) instanceof String))continue;
                String source=row.getString(2),value=row.getString(3);
                if(valid(source,3500)&&valid(value,14000))pairs.put(source,value);
            }
            return Collections.unmodifiableMap(pairs);
        }catch(JSONException|ClassCastException invalid){return Collections.emptyMap();}
    }
    /** A null translation deletes only this exact key. Never evict another correction. */
    static boolean set(Context c,String from,String to,String source,String translation){
        if(from==null||to==null||from.equals(to)||!Catalog46.TAG.matcher(from).matches()
                ||!Catalog46.TAG.matcher(to).matches()||!valid(source,3500)
                ||translation!=null&&!valid(translation,14000))return false;
        synchronized(LocalUsers.class){
            if(!LocalUsers.session(c).equals(LocalUsers.active(c)))return false;
            try{
                SharedPreferences p=Engine46.prefs(c);
                JSONArray rows=read(p),next=new JSONArray();
                for(int i=0;i<rows.length();i++){
                    JSONArray row=rows.getJSONArray(i);
                    if(!matches(row,from,to)||!source.equals(row.opt(2)))next.put(row);
                }
                if(translation!=null)next.put(new JSONArray().put(from).put(to).put(source).put(translation));
                if(next.length()>MAX)return false;
                String json=next.toString();
                if(json==null||json.length()>LIMIT)return false;
                if(next.length()==0)p.edit().remove(KEY).apply();
                else p.edit().putString(KEY,json).apply();
                return true;
            }catch(JSONException|ClassCastException invalid){return false;}
        }
    }
}
