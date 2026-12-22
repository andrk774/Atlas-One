package ru.fraza;

import android.content.*;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class SourceLinks33Test {
    final Context context=RuntimeEnvironment.getApplication();
    final SharedPreferences cards=context.getSharedPreferences("data.fraza",0);
    final SharedPreferences reader=context.getSharedPreferences("data.reader",0);
    final String old="content://provider/book.epub";
    final Uri next=Uri.parse("content://provider/moved.epub");
    InputStream file(String data){return new ByteArrayInputStream(data.getBytes(StandardCharsets.UTF_8));}
    String row(boolean book,String digest,int n){
        return new JSONArray().put("Строка").put("Line").put(n*1533L).put(book?"":old)
            .put(book?old:"").put(n).put(4).put(digest).toString();
    }
    void select(String text){
        Shadows.shadowOf(context.getContentResolver()).registerInputStreamSupplier(next,()->file(text));
    }
    @Test public void movingBookPreservesUnrelatedVideoBookmarksParagraphsAndProgress() throws Exception {
        String digest=SourceLinks.hash(file("abc"));
        String other=row(false,digest,1);
        cards.edit().putString("card1",row(true,digest,2)).putString("card2",row(true,digest,3))
            .putLong("atcard2",1321).putInt("lvlcard2",3).putString("card3",other).apply();
        reader.edit().putString("doc",old).putString("marks."+old+".2","Заметка").putInt(old,3).apply();
        select("abc");
        SourceLinks change=SourceLinks.prepare(context,old,true,next);
        assertEquals(2,change.count);
        assertEquals(old,new JSONArray(cards.getString("card1","")).getString(4));
        assertTrue(change.apply(context));
        assertEquals(other,cards.getString("card3",""));
        JSONArray second=new JSONArray(cards.getString("card2",""));
        assertEquals(next.toString(),second.getString(4));assertEquals(3,second.getInt(5));assertEquals(4,second.getInt(6));
        assertEquals(next.toString(),new JSONArray(cards.getString("card1","")).getString(4));
        assertEquals(1321,cards.getLong("atcard2",0));assertEquals(3,cards.getInt("lvlcard2",0));
        assertEquals(next.toString(),reader.getString("doc",""));
        assertEquals(3,reader.getInt(next.toString(),-1));
        assertEquals("Заметка",reader.getString("marks."+next+".2",""));
    }
    @Test public void sameLengthWrongVideoAndStaleConfirmationAreRejected() throws Exception {
        String original=row(false,SourceLinks.hash(file("abc")),9);
        cards.edit().putString("card1",original).apply();
        select("bad");
        try{SourceLinks.prepare(context,old,false,next);fail();}catch(IOException expected){}
        assertEquals(original,cards.getString("card1",""));
        select("abc");
        SourceLinks change=SourceLinks.prepare(context,old,false,next);
        cards.edit().putString("card2",original).apply();
        assertFalse(change.apply(context));
        assertEquals(original,cards.getString("card1",""));
        assertTrue(SourceLinks.prepare(context,old,false,next).apply(context));
        JSONArray video=new JSONArray(cards.getString("card2",""));
        assertEquals(next.toString(),video.getString(3));
        assertEquals(13797,video.getLong(2));
    }
    @Test public void legacyBookWithMissingOriginalRequiresMatchingTextAtEveryParagraph() throws Exception {
        String first=new JSONArray().put("Важное предложение").put("Text").put(0).put("").put(old).put(0).put(0).toString();
        String second=new JSONArray().put("Другой абзац").put("More").put(0).put("").put(old).put(1).put(0).toString();
        cards.edit().putString("cardA",first).putString("cardB",second).apply();
        Shadows.shadowOf(context.getContentResolver()).registerInputStreamSupplier(Uri.parse(old),()->{throw new SecurityException();});
        select("Важное предложение\nНе тот текст");
        try{SourceLinks.prepare(context,old,true,next);fail();}catch(IOException expected){}
        assertEquals(first,cards.getString("cardA",""));
        select("Важное предложение\nДругой абзац");
        assertTrue(SourceLinks.prepare(context,old,true,next).apply(context));
        assertEquals(next.toString(),new JSONArray(cards.getString("cardA","")).getString(4));
        assertEquals(next.toString(),new JSONArray(cards.getString("cardB","")).getString(4));
    }
}
