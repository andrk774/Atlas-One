package ru.drive;

import android.content.Context;
import android.media.*;
import android.media.session.PlaybackState;
import android.os.Looper;
import java.util.Collections;
import java.util.concurrent.TimeUnit;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowMediaPlayer;
import org.robolectric.shadows.util.DataSource;
import static org.junit.Assert.*;
import static ru.drive.Library.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class Reconnect33Test {
    @Test public void reconnectDuringCallDoesNotRestartTrackOrResumeBeforeFocus() throws Exception {
        Context ctx=RuntimeEnvironment.getApplication();
        String url="https://example.org/reconnect.mp3";
        add(settings(ctx),Collections.singletonList(entry("Трек",MUSIC,url)));
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(url),new ShadowMediaPlayer.MediaInfo(180000,1));
        DriveService service=Robolectric.buildService(DriveService.class).create().get();
        try{
            for(int i=0;i<400&&!service.loaded;i++){
                Thread.sleep(5);
                Shadows.shadowOf(Looper.getMainLooper()).idle();
            }
            assertTrue(service.loaded);
            service.resume();
            MediaPlayer player=service.player;
            service.select(()->0);
            assertSame(player,service.player);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(300,TimeUnit.MILLISECONDS);
            service.focusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT);
            service.resume();
            service.select(()->0);
            assertEquals(PlaybackState.STATE_PAUSED,service.state);
            service.focusChanged(AudioManager.AUDIOFOCUS_GAIN);
            assertEquals(PlaybackState.STATE_PLAYING,service.state);
            assertSame(player,service.player);
        }finally{service.onDestroy();}
    }
}
