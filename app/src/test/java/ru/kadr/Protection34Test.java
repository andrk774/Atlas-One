package ru.kadr;

import android.content.Intent;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class Protection34Test {
    @Test public void staleStopCannotOverwriteResultOrStopAnotherRecording(){
        Capture c=Robolectric.buildService(Capture.class).create().get();
        Capture.running=false;
        Capture.state="Запись сохранена";
        Intent stale=Capture.command(c,"stop");
        c.onStartCommand(stale,0,1);
        assertFalse(c.stopping);
        assertEquals("Запись сохранена",Capture.state);
        Capture.sessionId++;
        Capture.running=true;
        try{
            c.onStartCommand(stale,0,2);
            assertFalse(c.stopping);
        }finally{Capture.running=false;c.onDestroy();}
    }
    @Test public void singleUseTicketAndMaskedFailure(){
        String url="rtmp://example.org/app/test-private-key";
        String ticket=Live.stage(url);
        assertFalse(ticket.contains("test-private-key"));
        assertNull(Live.take("wrong"));
        assertEquals(url,Live.take(ticket));
        assertNull(Live.take(ticket));
        String[] command={"-loglevel","quiet",url};
        Live.scrub(command);
        assertFalse(String.join(" ",command).contains("test-private-key"));
    }
}
