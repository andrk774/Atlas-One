package ru.atlas.one;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.util.concurrent.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class PeerSecurityTest {
    @Test public void oneInviteOnlyAdmitsOneConcurrentPhone()throws Exception{
        Peer.Invitation invite=new Peer.Invitation("test",0);
        assertFalse(invite.claim("other",1));
        CyclicBarrier ready=new CyclicBarrier(2);
        ExecutorService pool=Executors.newFixedThreadPool(2);
        try{
            Callable<Boolean> claim=()->{ready.await(3,TimeUnit.SECONDS);return invite.claim("test",2);};
            Future<Boolean> first=pool.submit(claim),second=pool.submit(claim);
            assertNotEquals(first.get(),second.get());
            assertFalse(invite.claim("test",3));
            assertFalse(new Peer.Invitation("test",0).claim("test",120000));
        }finally{pool.shutdownNow();}
    }
    @Test public void calibrationAndStaticFrameDoNotReportFictitiousFps(){
        android.graphics.Bitmap chart=Peer.chart();assertEquals(480,chart.getWidth());assertEquals(720,chart.getHeight());
        PlaybackPipe.Rate fps=new PlaybackPipe.Rate();
        fps.sample(0,true);assertTrue(fps.sample(1000,true).contains("кадр"));
        assertEquals("ожидание",fps.sample(2200,false));
    }
    @Test public void unlockCannotResumeScreenOrSound(){
        CastService.Grant grant=new CastService.Grant("test",true,true);
        assertTrue(grant.visible(true,grant.since));
        assertFalse(grant.visible(false,grant.since+1));
        assertFalse(grant.visible(true,grant.since+2));
        assertFalse(grant.sound||grant.remote||grant.mayReconnect(grant.since+2));
    }
}
