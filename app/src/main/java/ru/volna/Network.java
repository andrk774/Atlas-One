package ru.volna;

import android.content.*;
import android.net.Uri;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;

final class Network {
    static void send(Home h,Uri uri){
        Intent share=new Intent(Intent.ACTION_SEND).setType(h.getContentResolver().getType(uri))
            .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        h.startActivity(Intent.createChooser(share,"Отправить через Quick Share или Wi-Fi"));
    }
    static void sync(Home h){
        String[] mixes=Library.mixes(h);
        h.choose("Плейлист через WebDAV • HTTPS",new String[]{"Загрузить с сервера","Выгрузить на сервер"},n->{
            if(n==1&&mixes.length==0){h.hint("Нет сохранённых плейлистов");return;}
            if(n==1)h.choose("Будут отправлены сетевые ссылки, включая параметры доступа",mixes,i->address(h,mixes[i]));
            else address(h,null);
        });
    }
    static boolean webdav(String url){
        if(!Playlist.valid(url))return false;
        URI target=URI.create(url);
        return "https".equalsIgnoreCase(target.getScheme())&&target.getRawUserInfo()==null&&target.getFragment()==null;
    }
    static boolean active(Home h){
        return !h.isFinishing()&&!h.isDestroyed()&&!h.kids()&&h.profile==h.getSharedPreferences("account",0).getInt("profile",0);
    }
    static void address(Home h,String name){
        h.ask(name==null?"Адрес файла JSON":"Записать JSON с заменой файла","https://…",url->{
            if(!active(h))return;
            if(!webdav(url)){h.hint("Нужен HTTPS-адрес без логина, пароля и фрагмента");return;}
            new Thread(()->{
                HttpURLConnection c=null;
                try{
                    if(!active(h))return;
                    c=(HttpURLConnection)new URL(url).openConnection();
                    c.setConnectTimeout(10000);c.setReadTimeout(15000);c.setInstanceFollowRedirects(false);
                    if(name==null){
                        if(c.getResponseCode()!=200)throw new IOException();
                        JSONArray arr;
                        try(InputStream in=c.getInputStream()){arr=new JSONArray(new String(Library.bytes(in,4000000),"UTF-8"));}
                        List<Playlist.Item> items=new ArrayList<>();
                        for(int i=0;i<arr.length();i++){
                            JSONArray r=arr.getJSONArray(i);if(Playlist.valid(r.getString(1)))items.add(new Playlist.Item(r.getString(0),r.getString(1),r.getString(2)));
                        }
                        h.runOnUiThread(()->{if(active(h))Library.saveNamed(h,items);});
                    }else{
                        JSONArray rows=new JSONArray();
                        for(Playlist.Item item:h.read("mix:"+name))if(Playlist.valid(item.url))rows.put(new JSONArray().put(item.title).put(item.url).put(item.group));
                        if(rows.length()==0||!active(h))throw new IOException();
                        c.setRequestMethod("PUT");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
                        try(OutputStream out=c.getOutputStream()){out.write(rows.toString().getBytes("UTF-8"));}
                        if(c.getResponseCode()/100!=2)throw new IOException();
                        h.runOnUiThread(()->{if(active(h))h.hint("Сетевые ссылки сохранены на сервере");});
                    }
                }catch(Exception ex){h.runOnUiThread(()->{if(active(h))h.hint("Проверьте адрес, доступ к файлу и наличие сетевых ссылок");});}
                finally{if(c!=null)c.disconnect();}
            }).start();
        });
    }
}
