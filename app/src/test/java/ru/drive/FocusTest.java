package ru.drive;
import android.content.*;
import android.media.*;
import android.media.session.PlaybackState;
import android.os.Looper;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowMediaPlayer;
import org.robolectric.shadows.util.DataSource;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import static ru.drive.Library.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk={28,35})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class FocusTest {
    @Test public void unplugDuringFocusLossMustNotRestart()throws Exception{loss(false);}
    @Test public void explicitStopCancelsPendingGain()throws Exception{loss(true);}
    private void loss(boolean stop)throws Exception{
        Context ctx=RuntimeEnvironment.getApplication();
        String url="https://example.org/test.mp3";
        add(settings(ctx),Collections.singletonList(entry("Звук",MUSIC,url)));
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(url),new ShadowMediaPlayer.MediaInfo(180000,1));
        DriveService s=Robolectric.buildService(DriveService.class).create().get();
        try{
            for(int i=0;i<450&&!s.loaded;i++){
                Thread.sleep(5);Shadows.shadowOf(Looper.getMainLooper()).idle();
            }
            assertTrue(s.loaded);s.resume();
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(300,TimeUnit.MILLISECONDS);
            assertEquals(PlaybackState.STATE_PLAYING,s.state);
            s.focusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT);
            assertTrue(s.resumeOnGain);
            if(stop)new DriveService.Keys().onReceive(ctx,new Intent().putExtra("button",5));
            else s.noisy.onReceive(ctx,new Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
            s.focusChanged(AudioManager.AUDIOFOCUS_GAIN);
            assertEquals(stop?PlaybackState.STATE_STOPPED:PlaybackState.STATE_PAUSED,s.state);
            if(stop){assertNull(s.current);assertNull(s.player);}
            assertFalse(s.resumeOnGain);assertNull(s.focus);
        }finally{s.onDestroy();}
        assertTrue(s.worker.isShutdown());assertTrue(s.waiting.isEmpty());
    }
}
