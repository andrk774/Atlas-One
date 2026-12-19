package ru.most;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import static org.junit.Assert.*;
public class TransferStopTest {
    @Test public void stopWhileWaitingDoesNotWriteTheLastBuffer(){
        AtomicBoolean stop=new AtomicBoolean();
        ByteArrayInputStream in=new ByteArrayInputStream(new byte[32]){
            public int read(byte[] b,int start,int length){
                int n=super.read(b,start,length);stop.set(true);return n;
            }
        };
        ByteArrayOutputStream dest=new ByteArrayOutputStream();
        assertThrows(InterruptedIOException.class,()->Transfer.copy(in,dest,32,0,stop::get,(n,all)->fail()));
        assertEquals(0,dest.size());
    }
    @Test public void zeroLengthResumeHonorsStop(){
        assertThrows(InterruptedIOException.class,()->Transfer.copy(new ByteArrayInputStream(new byte[0]),new ByteArrayOutputStream(),0,4,()->true,(n,all)->fail()));
    }
}
