package ru.kadr;
import android.media.MediaRecorder;
import android.os.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={28,35})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class StopTest {
    @Test public void stopOnlyOnceAndOffTheUiThread()throws Exception{
        Capture c=Robolectric.buildService(Capture.class).create().get();
        AtomicReference<Thread> stopped=new AtomicReference<>();
        AtomicInteger count=new AtomicInteger();
        CountDownLatch released=new CountDownLatch(1);
        // The same recorder stub must run on API 28, before the Context constructor.
        @SuppressWarnings("deprecation") MediaRecorder fake=new MediaRecorder(){
            @Override public void stop(){stopped.set(Thread.currentThread());count.incrementAndGet();}
            @Override public void release(){released.countDown();}
        };
        c.encoder=fake;
        Capture.running=Capture.started=true;
        c.finish(null);c.finish(null);
        assertTrue(released.await(4,TimeUnit.SECONDS));
        assertNotSame(Looper.getMainLooper().getThread(),stopped.get());
        assertEquals(1,count.get());
        for(int i=0;i<80 && Capture.running;i++){
            Thread.sleep(5);Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
        assertFalse(Capture.running);assertFalse(Capture.started);
        c.onDestroy();
    }
}
