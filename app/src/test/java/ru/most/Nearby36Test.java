package ru.most;
import org.junit.Test;
import java.util.zip.*;
import java.io.*;
import static org.junit.Assert.*;
public class Nearby36Test {
    @Test public void previewBoundedAndClean()throws Exception{
        File zip=File.createTempFile("offer",".zip");
        try{
            try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(zip))){
                for(int i=0;i<600;i++){
                    z.putNextEntry(new ZipEntry("Проект/"+i+"-документ-проверки\u202e.txt"));
                    z.write(new byte[]{10,20});z.closeEntry();
                }
            }
            byte[] data=Nearby.summary(zip);
            String preview=new String(data,"UTF-8");
            assertTrue(preview.contains("600 · 1200 Б"));
            assertFalse(preview.contains("\u202e"));assertTrue(data.length<65536);
            assertTrue(preview.contains("Ещё файлов"));
        }finally{zip.delete();}
    }
}
