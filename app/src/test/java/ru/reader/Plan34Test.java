package ru.reader;
import android.content.*;
import java.io.*;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class Plan34Test {
    final Context ctx=RuntimeEnvironment.getApplication();
    final SharedPreferences prefs=ctx.getSharedPreferences("test34",0);

    @Test public void sameNamedBooksAndUnicodeSearch()throws Exception{
        String a=Main.markKey("content://test/book/A/title.epub")+"27",b=Main.markKey("content://test/book/B/title.epub")+"27";
        prefs.edit().putString(a,"А").putString(b,"Б").apply();
        assertEquals("А",prefs.getString(a,""));assertEquals("Б",prefs.getString(b,""));
        assertEquals(Arrays.asList(0L,4L,1L<<32),Main.hits(new String[]{"дом ДОМ","домик"},"Дом"));
        assertEquals(Collections.singletonList(1L),Main.hits(new String[]{"а.б"},"."));
    }
    @Test public void missingSpineFile()throws Exception{
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        try(java.util.zip.ZipOutputStream z=new java.util.zip.ZipOutputStream(buf)){
            EpubTest.add(z,"META-INF/container.xml","<container><rootfiles><rootfile full-path='book.opf'/></rootfiles></container>");
            EpubTest.add(z,"book.opf","<package><manifest><item id='b' href='b.xhtml' media-type='application/xhtml+xml'/><item id='a' href='a.xhtml' media-type='application/xhtml+xml'/></manifest><spine><itemref idref='a'/><itemref idref='b'/></spine></package>");
            EpubTest.add(z,"b.xhtml","<html><body><p>Следующая</p></body></html>");
        }
        String text=Epub.read(ctx.getCacheDir(),new ByteArrayInputStream(buf.toByteArray()));
        assertTrue(text,text.contains("Глава 1 недоступна")&&text.contains("Следующая"));
    }
}
