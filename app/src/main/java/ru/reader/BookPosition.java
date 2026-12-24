package ru.reader;

import android.content.SharedPreferences;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

/** Positions follow the extracted paragraph sequence, independent of provider, title and font. */
final class BookPosition {
    static String key(String[] rows)throws Exception{
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        for(String row:rows){
            byte[] bytes=row.getBytes(StandardCharsets.UTF_8);
            for(int shift=24;shift>=0;shift-=8)digest.update((byte)(bytes.length>>>shift));
            digest.update(bytes);
        }
        return "book.position."+java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(digest.digest());
    }
    static int read(SharedPreferences prefs,String uri,String key,int target,int length){
        String known=prefs.getString("book.key."+uri,"");
        int fallback=known.isEmpty()||known.equals(key)?prefs.getInt(uri,0):0;
        int value=target>=0?target:prefs.getInt(key,fallback);
        return Math.max(0,Math.min(length-1,value));
    }
    static void save(SharedPreferences prefs,String uri,String key,int position){
        SharedPreferences.Editor editor=prefs.edit().putInt(uri,position);
        if(!key.isEmpty())editor.putString("book.key."+uri,key).putInt(key,position);
        editor.apply();
    }
}
