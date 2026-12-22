package ru.most;

import java.io.*;
import java.security.MessageDigest;
import java.util.Arrays;
import java.security.DigestOutputStream;
import org.junit.Test;
import static org.junit.Assert.*;

public class ResumeRangeTest {
    @Test public void refusesInvalidOrShiftedRangeAndRecognizesFinishedCopy(){
        assertTrue(Transfer.validRange("bytes 23-99/100",23,77));
        assertFalse(Transfer.validRange("bytes 22-99/100",23,77));
        assertFalse(Transfer.validRange("bytes 23-99/128",23,77));
        assertTrue(Transfer.validRange("bytes */100",100,0));
        assertFalse(Transfer.validRange("bytes */99",100,0));
    }
    // A deterministic GiB with a different block number every 64 KiB.
    // No disk allocation, full-file buffer or real device is required.
    @Test public void oneGiBInterruptedAtHalfwayResumesAtExactOffset()throws Exception{
        long length=1L<<30,half=length/2;
        MessageDigest original=MessageDigest.getInstance("SHA-256");
        MessageDigest received=MessageDigest.getInstance("SHA-256");
        class Blocks extends InputStream{
            long position,end;
            Blocks(long start,long end){this.position=start;this.end=end;}
            public int read(){throw new AssertionError("A block read is required");}
            public int read(byte[] b,int off,int count){
                if(position==end)return -1;
                assertEquals(65536,count);
                b[off]=(byte)(position>>>16);b[off+1]=(byte)(position>>>24);
                position+=count;
                return count;
            }
        }
        byte[] block=new byte[65536];
        Blocks whole=new Blocks(0,length);
        while(whole.read(block,0,block.length)>0)original.update(block);
        long[] delivered={0};
        OutputStream sink=new DigestOutputStream(new OutputStream(){
            public void write(int b){throw new AssertionError();}
            public void write(byte[] b,int off,int n){delivered[0]+=n;}
        },received);
        assertThrows(EOFException.class,()->Transfer.copy(new Blocks(0,half),sink,length,0,()->false,(n,total)->{}));
        assertEquals(half,delivered[0]);
        Transfer.copy(new Blocks(delivered[0],length),sink,length-half,half,()->false,(n,total)->assertEquals(length,total));
        assertEquals(length,delivered[0]);
        assertArrayEquals(original.digest(),received.digest());
    }
    @Test public void interruptedCopyAndResumeProduceOneOriginalDigest()throws Exception{
        byte[] bytes=new byte[1048576];
        new java.util.Random(27).nextBytes(bytes);
        int half=bytes.length/2;
        ByteArrayOutputStream dest=new ByteArrayOutputStream();
        assertThrows(EOFException.class,()->Transfer.copy(new ByteArrayInputStream(bytes,0,half),dest,bytes.length,0,()->false,(n,total)->{}));
        assertEquals(half,dest.size());
        Transfer.copy(new ByteArrayInputStream(bytes,half,half),dest,half,half,()->false,(n,total)->assertEquals(bytes.length,total));
        assertEquals(bytes.length,dest.size());
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        assertTrue(Arrays.equals(hash.digest(bytes),hash.digest(dest.toByteArray())));
    }
    @Test public void copyNamesPreserveExtension(){
        assertEquals("one.test (01234567-2).txt",Main.copyName("one.test.txt","0123456789",2));
        assertEquals(".env (01234567)",Main.copyName(".env","0123456789",0));
    }
}
