package ru.most;

import org.junit.Test;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;

public class TransferIsolationTest {
    @Test public void separateIncomingPathsBeforeWriting()throws Exception{
        Set<String> names=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        assertEquals("Foto.jpg",Main.reserve(names,"x/Foto.jpg","Foto.jpg","12345678"));
        assertEquals("foto (12345678).jpg",Main.reserve(names,"X/foto.jpg","foto.jpg","12345678"));
        assertEquals("foto.jpg",Main.reserve(names,"y/foto.jpg","foto.jpg","12345678"));
    }
    @Test public void cancelledOrTruncatedPackCannotReplacePrevious()throws Exception{
        File stage=File.createTempFile("stage",".zip"),ready=File.createTempFile("ready",".zip");
        try{
            Files.write(ready.toPath(),new byte[]{12});
            assertThrows(IOException.class,()->Main.publish(stage,ready,1,1));
            try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(stage))){z.putNextEntry(new ZipEntry("a/b/"));}
            assertThrows(InterruptedIOException.class,()->Main.publish(stage,ready,1,2));
            assertArrayEquals(new byte[]{12},Files.readAllBytes(ready.toPath()));
            Main.publish(stage,ready,2,2);
            try(ZipFile z=new ZipFile(ready)){assertTrue(z.getEntry("a/b/").isDirectory());}
        }finally{stage.delete();ready.delete();}
    }
    @Test public void lateConfirmationCannotApproveAnotherArchive(){
        Main.Approval first=new Main.Approval(1),next=new Main.Approval(2);
        first.revoke();first.approve(1);first.approve(2);
        assertFalse(first.accepted(1));assertFalse(first.accepted(2));
        assertFalse(next.accepted(2));next.approve(2);assertTrue(next.accepted(2));
    }
}
