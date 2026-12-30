package ru.nositel;

import static org.junit.Assert.*;
import java.io.*;
import java.util.*;
import org.junit.Test;

public class ImageReaderTest {
    @Test public void cancellationDuringFinalReadStopsDigestAndMap()throws Exception{
        boolean[] stopped={false};
        InputStream in=new ByteArrayInputStream(new byte[0]){
            @Override public int read(byte[] b,int off,int len){stopped[0]=true;return -1;}
        };
        assertThrows(InterruptedIOException.class,()->ImageReader.digest(in,1024,()->stopped[0]));
        stopped[0]=false;
        ByteArrayOutputStream saved=new ByteArrayOutputStream();
        assertThrows(InterruptedIOException.class,()->ImageReader.blocks(in,new DataOutputStream(saved),null,()->stopped[0]));
        assertEquals(0,saved.size());
    }
    @Test public void emptyIsReadableAndMissingIsNot()throws Exception{
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            ImageReader.digest(new ByteArrayInputStream(new byte[0]),65536,()->false).sha);
        assertThrows(IOException.class,()->ImageReader.digest(null,65536,()->false));
        byte[] bytes=new byte[1499999];new Random(42).nextBytes(bytes);
        assertEquals(ImageReader.digest(new ByteArrayInputStream(bytes),65536,()->false).sha,
                     ImageReader.digest(new ByteArrayInputStream(bytes),1048576,()->false).sha);
    }
    @Test public void blockMapAndReadOnlySpeed()throws Exception{
        byte[] bytes=new byte[ImageReader.BLOCK+99];
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        ImageReader.blocks(new ByteArrayInputStream(bytes),new DataOutputStream(data),null,()->false);
        bytes[ImageReader.BLOCK]=2;
        String report=ImageReader.blocks(new ByteArrayInputStream(bytes),null,new DataInputStream(new ByteArrayInputStream(data.toByteArray())),()->false);
        assertTrue(report,report.contains("4194304–4194402"));
        byte[] before=bytes.clone();
        assertTrue(ImageReader.speed(new ByteArrayInputStream(bytes),()->false).contains("Медиана"));
        assertArrayEquals(before,bytes);
    }
    @Test public void exactOffsetsIncludeTailAndOverflowSafeBudget()throws Exception{
        byte[] a=new byte[131072],b=new byte[131075];b[0]=b[65536]=b[131071]=1;
        String report=ImageReader.compare(new ByteArrayInputStream(a),new ByteArrayInputStream(b),()->false);
        for(String range:new String[]{"0–0","65536–65536","131071–131071","131072–131074"})assertTrue(report,report.contains(range));
        assertEquals("Не хватает 18446744073709551614 байт",ImageReader.budget(Long.MAX_VALUE,0,Long.MAX_VALUE));
        assertEquals("Останется 27 байт",ImageReader.budget(3,40,10));
    }
    @Test public void conflictInSingleImageList(){
        assertThrows(IOException.class,()->Main.sums("a".repeat(64)+" *image\n"+"b".repeat(64)+"  ./image","image"));
    }
    @Test public void gnuManifestPreservesFileNameAfterModeMarker()throws Exception{
        String a="a".repeat(64),b="b".repeat(64);
        String rows=a+"  image.iso\n"+b+"   image.iso\n"+b+"  image.iso \n"+b+"  *image.iso";
        assertTrue(Main.sums(rows,"image.iso").get(0).startsWith(a));
        for(String name:new String[]{" image.iso","image.iso ","*image.iso"})
            assertTrue(Main.sums(rows,name).get(0).startsWith(b));
        for(String row:new String[]{a+" *image.iso",a+"  ./image.iso",a+"\timage.iso",a,"SHA256 (image.iso) = "+a})
            assertEquals(1,Main.sums(row,"image.iso").size());
    }

    @Test public void rejectNonFinalShortBlockAndInvalidBuffer(){
        byte[] empty={};
        assertThrows(IOException.class,()->ImageReader.digest(new ByteArrayInputStream(empty),0,()->false));
        assertThrows(InterruptedIOException.class,()->ImageReader.digest(new ByteArrayInputStream(empty),1024,()->true));
        byte[] map=new byte[76];map[3]=1;map[39]=1;
        assertThrows(IOException.class,()->ImageReader.blocks(new ByteArrayInputStream(empty),null,
            new DataInputStream(new ByteArrayInputStream(map)),()->false));
    }
}
