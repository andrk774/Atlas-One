package ru.kadr;
import android.media.MediaRecorder;
import android.os.Looper;
import java.io.File;
import java.nio.file.Files;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class Interrupted33Test {
    @Test public void recorderFailureRetainsDraftAndOriginalCause() throws Exception {
        Capture service=Robolectric.buildService(Capture.class).create().get();
        File draft=File.createTempFile("capture-",".part",service.getCacheDir());
        try{
            Files.write(draft.toPath(),new byte[]{1,2});
            @SuppressWarnings("deprecation") MediaRecorder broken=new MediaRecorder(){
                @Override public void stop(){throw new IllegalStateException();}
                @Override public void release(){}
            };
            service.temp=draft;
            service.encoder=broken;
            Capture.running=Capture.started=true;
            service.finish("Мало свободного места");
            service.finish("Доступ отозван");
            for(int i=0;i<200&&Capture.running;i++){
                Thread.sleep(5);
                Shadows.shadowOf(Looper.getMainLooper()).idle();
            }
            assertFalse(Capture.running);
            assertTrue(Main.draft(draft));
            assertTrue(Capture.state,Capture.state.contains("Мало свободного места"));
            assertTrue(Capture.state,Capture.state.contains("черновик"));
        }finally{draft.delete();service.onDestroy();}
    }
}
