package ru.paket;
import org.junit.*;
import static org.junit.Assert.*;
import java.util.zip.*;
import java.io.*;
public class Review34Test {
    @Test public void formatAndPseudo(){
        assertEquals(ApkReview.args("%s %d"),ApkReview.args("%2$d %1$s"));
        assertNotEquals(ApkReview.args("%s %d"),ApkReview.args("%s"));
        assertEquals(ApkReview.args("%1$s %1$s"),ApkReview.args("%s %<s"));
        String text="Запись %1$s, 50%%";
        assertEquals(ApkReview.args(text),ApkReview.args(ApkReview.pseudo(text)));
    }
    @Test public void archiveBreakdown()throws Exception{
        File f=File.createTempFile("apk-review-",".apk");
        try{
            try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(f))){
                for(String part:new String[]{"classes.dex","lib/test.so","res/a","other"}){
                    z.putNextEntry(new ZipEntry(part));z.write(new byte[13]);z.closeEntry();
                }
            }
            assertTrue(ApkReview.sizeReport(f).contains("/ 52"));
        }finally{f.delete();}
    }
}
