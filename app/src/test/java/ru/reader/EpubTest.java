package ru.reader;
import java.io.*;
import java.util.zip.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class EpubTest {
    @Test public void plainTextStartingWithPkIsNotAnArchive()throws Exception{
        File cache=new File(System.getProperty("java.io.tmpdir"));
        for(String text:new String[]{"PK","PK — обозначение формата"}){
            byte[] bytes=text.getBytes("UTF-8");
            assertEquals(text,Epub.read(cache,new ByteArrayInputStream(bytes)));
        }
    }
    static void add(ZipOutputStream z,String name,String value)throws Exception{
        z.putNextEntry(new ZipEntry(name));z.write(value.getBytes("UTF-8"));z.closeEntry();
    }
    @Test public void orderedBodyWithoutScripts()throws Exception{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(bytes)){
            add(z,"META-INF/container.xml","<container><rootfiles><rootfile full-path='book/book.opf'/></rootfiles></container>");
            add(z,"book/book.opf","<package><manifest><item id='b' href='b.xhtml' media-type='application/xhtml+xml'/><item id='a' href='a.xhtml' media-type='application/xhtml+xml'/></manifest><spine><itemref idref='a'/><itemref idref='b'/></spine></package>");
            add(z,"book/b.xhtml","<html><body><div>Два</div></body></html>");
            add(z,"book/a.xhtml","<!DOCTYPE html><html><head><title>Hide</title></head><body><p>Один</p><script>Hide</script></body></html>");
        }
        String text=Epub.read(new File(System.getProperty("java.io.tmpdir")),new ByteArrayInputStream(bytes.toByteArray()));
        assertEquals("Один Два",text.trim().replaceAll("\\s+"," "));
    }
    @Test public void extraDtdCannotHideBehindHtmlDoctype()throws Exception{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(bytes)){
            add(z,"META-INF/container.xml","<container><rootfile full-path='content.opf'/></container>");
            add(z,"content.opf","<package><item id='a' href='a.xhtml' media-type='application/xhtml+xml'/><itemref idref='a'/></package>");
            add(z,"a.xhtml","<!DOCTYPE html><!DOCTYPE html SYSTEM 'about:blank'><html><body>text</body></html>");
        }
        IOException ex=assertThrows(IOException.class,()->Epub.read(new File(System.getProperty("java.io.tmpdir")),new ByteArrayInputStream(bytes.toByteArray())));
        assertTrue(ex.getMessage().contains("DTD"));
    }
}
