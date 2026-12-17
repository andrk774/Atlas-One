package ru.volna;

import android.graphics.*;
import java.io.*;
import java.net.*;
import org.json.*;

final class Covers {
    static byte[] fetch(String url,int limit)throws Exception{
        if(!url.startsWith("https://"))throw new IOException();
        URLConnection conn=new URL(url).openConnection();conn.setConnectTimeout(8000);conn.setReadTimeout(8000);
        try(InputStream in=conn.getInputStream()){return Library.bytes(in,limit);}
    }
    static Bitmap find(String artist,String title){
        try{
            String query=URLEncoder.encode(artist+" "+title,"UTF-8");
            String json=new String(fetch("https://itunes.apple.com/search?entity=song&limit=1&term="+query,100000),"UTF-8");
            String url=new JSONObject(json).getJSONArray("results").getJSONObject(0).getString("artworkUrl100");
            byte[] data=fetch(url.replace("100x100bb","600x600bb"),2000000);
            return BitmapFactory.decodeByteArray(data,0,data.length);
        }catch(Exception ex){return null;}
    }
}
