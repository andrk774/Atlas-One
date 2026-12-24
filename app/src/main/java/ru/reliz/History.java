package ru.reliz;

import android.content.SharedPreferences;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.time.*;
import java.time.format.DateTimeFormatter;

/** Small local notes archive. The last successful response survives failed refreshes. */
final class History {
    private static final int LIMIT=12;
    static String date(long value){
        return value<=0?"ещё нет":java.text.DateFormat.getDateTimeInstance().format(new Date(value));
    }
    static String freshness(long updated,long now){
        if(updated<=0)return "проверок пока нет";
        if(updated>now)return "проверьте часы устройства";
        long m=(now-updated)/60000;
        return m<1?"меньше минуты назад":m<60?m+" мин назад":m<1440?m/60+" ч назад":m/1440+" дн. назад";
    }
    static String offline(SharedPreferences p,String url){
        JSONArray saved=archive(p,url).optJSONArray(0);
        if(saved==null)return "На устройстве ещё нет описания версии";
        long updated=p.getLong("time"+url,0);
        return saved.optString(0)+" · "+freshness(updated,System.currentTimeMillis())+"\n"+
            date(updated)+"\n\n"+saved.optString(1);
    }
    static long retry(String value,long now){
        try{
            long seconds=Long.parseLong(value);
            if(seconds>=0)return Math.addExact(now,Math.multiplyExact(seconds,1000L));
        }catch(Exception ignored){}
        try{return ZonedDateTime.parse(value,DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli();}
        catch(Exception ignored){return 0;}
    }
    static JSONArray archive(SharedPreferences p,String url){
        try{return new JSONArray(p.getString("notes"+url,"[]"));}
        catch(JSONException invalid){return new JSONArray();}
    }
    static synchronized void save(SharedPreferences p,String url,String[] release,String etag)throws JSONException{
        if(!p.contains(url))return;
        JSONArray old=archive(p,url),items=new JSONArray();
        String body=release[1];
        if(body.length()>32000){body=body.substring(0,32000)+"…";etag="";}
        items.put(new JSONArray().put(release[0]).put(body));
        for(int i=0;i<old.length()&&items.length()<LIMIT;i++){
            JSONArray row=old.getJSONArray(i);
            if(!row.getString(0).equals(release[0]))items.put(row);
        }
        p.edit().putLong("time"+url,System.currentTimeMillis()).putString("notes"+url,items.toString())
            .putString("etag"+url,etag).remove("error"+url).apply();
    }
    static String[] refresh(SharedPreferences p,String url)throws Exception{
        try{
            String[] value;String etag="";
            if(Sources.known(url))value=Sources.versions(url);
            else{
                boolean github=url.startsWith("https://github.com/");
                String key=github?"retry.github":"retry.gitlab";
                long due=p.getLong(key,0);
                if(due>System.currentTimeMillis())throw new IOException("Следующая проверка • "+date(due));
                boolean preview=github&&p.getBoolean("preview"+url,false);
                HttpURLConnection c=Main.connection(url,preview);
                try{
                    etag=p.getString("etag"+url,"");
                    JSONArray previous=archive(p,url).optJSONArray(0);
                    if(!etag.isEmpty()&&previous!=null)c.setRequestProperty("If-None-Match",etag);
                    int status=c.getResponseCode();
                    if(status==304&&previous!=null)value=new String[]{previous.getString(0),previous.getString(1)};
                    else if(status==200){
                        String body=Desk.text(c.getInputStream());
                        JSONObject j=preview?Main.select(new JSONArray(body),true):new JSONObject(body);
                        value=new String[]{j.getString("tag_name"),j.optString(github?"body":"description","")};
                        etag=Objects.toString(c.getHeaderField("ETag"),"");
                    }else{
                        long next=retry(c.getHeaderField("Retry-After"),System.currentTimeMillis());
                        if(next>System.currentTimeMillis()){
                            p.edit().putLong(key,next).apply();
                            throw new IOException("HTTP "+status+" • повтор после "+date(next));
                        }
                        throw new IOException("HTTP "+status);
                    }
                }finally{c.disconnect();}
                if(github&&preview!=p.getBoolean("preview"+url,false))throw new IOException("Канал обновлений изменён. Повторите проверку.");
            }
            save(p,url,value,etag);
            return value;
        }catch(Exception failure){
            String reason=failure.getClass()==IOException.class?failure.getMessage():"Источник недоступен";
            if(p.contains(url))p.edit().putString("error"+url,reason).apply();
            throw failure;
        }
    }
    static String search(SharedPreferences p,String url,String needle){
        StringBuilder results=new StringBuilder();JSONArray notes=archive(p,url);
        for(int i=0;i<notes.length();i++){
            JSONArray row=notes.optJSONArray(i);if(row==null)continue;
            String entry=row.optString(0)+"\n"+row.optString(1);
            if(entry.toLowerCase(Locale.ROOT).contains(needle.toLowerCase(Locale.ROOT)))results.append(entry).append("\n\n");
        }
        return results.length()==0?"В архиве нет совпадений":results.toString();
    }
    static boolean notify(SharedPreferences p,String url,String tag){
        return !p.getBoolean("silent"+url,false)&&!tag.equals(p.getString("skip"+url,""))&&!tag.equals(p.getString("alert"+url,""));
    }
}
