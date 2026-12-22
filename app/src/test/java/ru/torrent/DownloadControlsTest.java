package ru.torrent;

import java.io.*;
import java.util.concurrent.*;
import ru.tools.Downloads;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class DownloadControlsTest {
    @Test public void pauseResumesAtSameByteAndNeverPublishesCredentials()throws Exception{
        CountDownLatch waiting=new CountDownLatch(1);
        FutureTask<Integer> read=new FutureTask<>(()->Downloads.run("SFTP","file.bin","sftp://login:secret@example.org/private?token=hidden",2,()->{
            InputStream in=Downloads.track(new ByteArrayInputStream(new byte[]{1,2}));
            assertEquals(1,in.read());
            Downloads.Item item=Downloads.list().get(0);
            item.pause(true);waiting.countDown();
            return in.read();
        }));
        Thread worker=new Thread(read);worker.start();
        try{
            assertTrue(waiting.await(5,TimeUnit.SECONDS));
            Downloads.Item item=Downloads.list().get(0);
            assertTrue(item.paused());
            assertTrue(item.label().contains("50%"));
            assertTrue(item.label().contains("example.org"));
            for(String secret:new String[]{"login","secret","private","token","hidden"})assertFalse(item.label().contains(secret));
            assertFalse(read.isDone());item.pause(false);
            assertEquals(2,(int)read.get(5,TimeUnit.SECONDS));
            assertFalse(item.active());
        }finally{worker.interrupt();}
    }
    @Test public void failedJobNeedsExplicitActionBeforeRetry()throws Exception{
        java.util.concurrent.atomic.AtomicInteger tries=new java.util.concurrent.atomic.AtomicInteger();
        assertThrows(IOException.class,()->Downloads.run("HTTPS","file.apk","https://example.org",-1,
            host->tries.incrementAndGet(),()->{throw new IOException("private detail");}));
        Downloads.Item item=Downloads.list().get(0);
        assertTrue(item.canRetry());assertEquals(0,tries.get());
        assertFalse(item.label().contains("private detail"));
        item.retry(null);assertEquals(1,tries.get());
    }
    @Test public void cancelAlsoWakesPausedWorker()throws Exception{
        assertThrows(InterruptedIOException.class,()->Downloads.run("HTTPS","release.apk",()->{
            Downloads.Item item=Downloads.list().get(0);
            item.pause(true);item.cancel();
            return Downloads.track(new ByteArrayInputStream(new byte[1])).read();
        }));
    }
}
