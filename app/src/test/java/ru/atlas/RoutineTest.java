package ru.atlas;
import org.junit.Test;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
import static org.junit.Assert.*;
public class RoutineTest {
    @Test public void checkCorruption()throws Exception{
        File f=File.createTempFile("routine",".zip");
        try{
            byte[] bytes={12,18,31};
            CRC32 crc=new CRC32();crc.update(bytes);
            try(ZipOutputStream zip=new ZipOutputStream(new FileOutputStream(f))){
                ZipEntry e=new ZipEntry("t");e.setMethod(ZipEntry.STORED);
                e.setCrc(crc.getValue());e.setSize(3);e.setCompressedSize(3);zip.putNextEntry(e);zip.write(bytes);zip.closeEntry();
            }
            Routine.verify(f);
            byte[] all=Files.readAllBytes(f.toPath());all[31]^=1;Files.write(f.toPath(),all);
            try{Routine.verify(f);fail();}catch(IOException ok){}
        }finally{f.delete();}
    }
}
