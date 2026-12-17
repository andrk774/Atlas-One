package ru.reliz;

import android.util.JsonReader;
import java.io.*;
import java.net.*;
import java.security.*;
import java.util.*;
import org.json.*;

/** Public version listings are display-only. No APK links are derived from index records. */
final class Sources {
    static final String FD="https://f-droid.org/packages/",IZ="https://apt.izzysoft.de/fdroid/index/apk/";
    static final String REPO="https://apt.izzysoft.de/fdroid/repo/";
    static boolean known(String url){return url.startsWith(FD)||url.startsWith(IZ);}
    static boolean valid(String id){return id!=null&&id.length()<=255&&id.matches("[A-Za-z][\\w]*(\\.[A-Za-z][\\w]*)+");}
    static String[] versions(String url)throws Exception{
        boolean fd=url.startsWith(FD);
        String id=url.substring((fd?FD:IZ).length());
        if(!valid(id))throw new IOException("Проверьте имя пакета");
        String code;
        if(fd){
            JSONObject record=read("https://f-droid.org/api/v1/packages/"+id);
            code=fdCode(record,id);
        }else{
            code=izzy().get(id);
            if(code==null)throw new IOException("Пакет не найден в индексе IzzyOnDroid");
        }
        return new String[]{code,id+"\n"+(fd?"F-Droid • рекомендуемая версия":"IzzyOnDroid • максимальный код версии")+"\n"+code+
            "\n\nТолько для справки. Совместимость, источник и подпись APK проверяются отдельно."};
    }
    static String fdCode(JSONObject record,String id)throws Exception{
        if(!id.equals(record.getString("packageName")))throw new IOException("Ответ для другого пакета");
        long code=record.getLong("suggestedVersionCode");
        JSONArray list=record.getJSONArray("packages");
        for(int i=0;i<list.length();i++){
            JSONObject row=list.getJSONObject(i);
            if(row.getLong("versionCode")==code)return row.optString("versionName","")+" ("+code+")";
        }
        throw new IOException("Нет рекомендуемой версии");
    }
    static HttpURLConnection open(String url)throws IOException{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setConnectTimeout(10000);c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent","Reliz-Android/0.6");c.setInstanceFollowRedirects(false);
        try{if(c.getResponseCode()!=200)throw new IOException("Каталог недоступен • "+c.getResponseCode());return c;}
        catch(IOException e){c.disconnect();throw e;}
    }
    static JSONObject read(String url)throws Exception{
        HttpURLConnection c=open(url);
        try{return new JSONObject(Desk.text(c.getInputStream()));}finally{c.disconnect();}
    }
    static Map<String,String> cache;
    static String digest;
    static long timestamp;
    static synchronized Map<String,String> izzy()throws Exception{
        if(cache!=null&&android.os.SystemClock.elapsedRealtime()-timestamp<1800000)return cache;
        JSONObject index=read(REPO+"entry.json").getJSONObject("index");
        String hash=index.getString("sha256");
        if(!"/index-v2.json".equals(index.getString("name"))||index.getLong("size")>40L<<20)throw new IOException("Проверьте формат индекса");
        if(cache!=null&&hash.equals(digest)){timestamp=android.os.SystemClock.elapsedRealtime();return cache;}
        HttpURLConnection c=open(REPO+"index-v2.json");
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FilterInputStream(c.getInputStream()){
            long left=index.optLong("size");
            public int read(byte[] b,int off,int len)throws IOException{
                if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                int n=super.read(b,off,len);
                if(n>0&&(left-=n)<0)throw new IOException("Размер индекса изменился");return n;
            }
        };JsonReader reader=new JsonReader(new InputStreamReader(new DigestInputStream(in,md),"UTF-8"))){
            Map<String,String> all=parse(reader);
            if(reader.peek()!=android.util.JsonToken.END_DOCUMENT)throw new IOException("Неполный индекс");
            StringBuilder value=new StringBuilder();for(byte b:md.digest())value.append(String.format(Locale.ROOT,"%02x",b&255));
            if(!hash.equalsIgnoreCase(value.toString())||all.isEmpty())throw new IOException("Не удалось сверить индекс IzzyOnDroid");
            digest=hash;timestamp=android.os.SystemClock.elapsedRealtime();return cache=all;
        }finally{c.disconnect();}
    }
    static Map<String,String> parse(JsonReader r)throws Exception{
        Map<String,String> result=new HashMap<>();r.beginObject();
        while(r.hasNext()){
            if(!"packages".equals(r.nextName())){r.skipValue();continue;}
            r.beginObject();
            while(r.hasNext()){
                String id=r.nextName();long max=-1;r.beginObject();
                while(r.hasNext()){
                    if(!"versions".equals(r.nextName())){r.skipValue();continue;}
                    r.beginObject();
                    while(r.hasNext()){
                        r.nextName();r.beginObject();
                        while(r.hasNext()){
                            if(!"manifest".equals(r.nextName())){r.skipValue();continue;}
                            r.beginObject();
                            while(r.hasNext()){
                                if("versionCode".equals(r.nextName()))max=Math.max(max,r.nextLong());else r.skipValue();
                            }r.endObject();
                        }r.endObject();
                    }r.endObject();
                }r.endObject();
                if(max>=0&&valid(id))result.put(id,Long.toString(max));
            }r.endObject();
        }r.endObject();return result;
    }
}
