package ru.drive;

import android.content.*;
import android.media.*;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.*;
import java.util.*;
import java.io.*;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowMediaPlayer;
import org.robolectric.shadows.util.DataSource;
import static org.junit.Assert.*;
import static ru.drive.Library.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,28,29,34,35,36})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class DriveTest {
    final Context c=RuntimeEnvironment.getApplication();
    void idle(long ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(ms,TimeUnit.MILLISECONDS);}
    DriveService service(){
        DriveService instance=Robolectric.buildService(DriveService.class).create().get();
        for(int i=0;i<400&&!instance.loaded;i++){
            try{Thread.sleep(5);}catch(Exception e){throw new AssertionError(e);}
            idle(2);
        }
        assertTrue(instance.loaded);
        return instance;
    }
    @Test public void catalog()throws Exception{
        System.out.println(c.getPackageName()+" API "+Build.VERSION.SDK_INT);
        List<JSONArray> songs=new ArrayList<>();
        for(int i=0;i<46;i++)songs.add(entry("Глава "+i,BOOK,"content://demo/"+i));
        add(settings(c),songs);add(settings(c),songs);
        List<Track> list=read(c);
        assertEquals(46,list.size());
        assertEquals(38,match(list,"гЛАВА 38"));
        assertEquals(-1,match(list,"отсутствует"));
        settings(c).edit().putString("last",list.get(38).id).apply();
        DriveService s=service();
        assertNotNull(s.onGetRoot("com.google.android.projection.gearhead",14777,null));
        assertNull(s.onGetRoot("org.untrusted",14777,null));
        assertEquals(2,s.browse(DriveService.ROOT).size());
        assertEquals(list.get(38).id,s.browse(DriveService.RECENT).get(0).getMediaId());
        String id="g/"+BOOK+"/";
        assertEquals(41,s.browse(id+"0").size());
        assertTrue(s.browse(id+"0").get(40).isBrowsable());
        assertEquals(6,s.browse(id+"40").size());
        assertTrue(s.browse(id+"-2").isEmpty());
        assertTrue(s.browse(id+"x").isEmpty());
        s.onDestroy();
    }
    @Test public void rssAndText()throws Exception{
        assertFalse(link("http://example.org"));
        assertFalse(link("https://u:p@example.org/"));
        String xml="<rss><channel><item><title>Ночной эфир</title><enclosure url='https://example.org/a' type='audio/mpeg'/></item>"
            +"<item><enclosure url='https://example.org/b' type='video/mp4'/></item>"
            +"<item><enclosure url='http://example.org/c'/></item></channel></rss>";
        List<JSONArray> clips=parse(xml.getBytes("UTF-8"));
        assertEquals(1,clips.size());
        assertEquals("Ночной эфир",clips.get(0).getString(0));
        assertEquals(POD,clips.get(0).getString(1));
        List<String> split=split("я".repeat(2999)+"😀\r\nНовая строка");
        assertEquals(3,split.size());
        assertEquals("😀",split.get(1));
        try{bytes(new ByteArrayInputStream(new byte[5]),4);fail();}catch(IOException ok){}
    }
    @Test public void playbackAndFocus()throws Exception{
        String url="https://example.org/play.mp3";
        String url2="https://example.org/next.mp3";
        add(settings(c),List.of(entry("Море",MUSIC,url),entry("Горы",MUSIC,url2)));
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(url),new ShadowMediaPlayer.MediaInfo(180000,1));
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(url2),new ShadowMediaPlayer.MediaInfo(180000,1));
        DriveService s=service();
        s.resume();idle(200);
        assertEquals(PlaybackState.STATE_PLAYING,s.state);
        assertEquals("Море",s.current.title);
        s.focusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK);
        assertTrue(s.ducked);
        s.focusChanged(AudioManager.AUDIOFOCUS_GAIN);assertFalse(s.ducked);
        s.focusChanged(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT);
        assertEquals(PlaybackState.STATE_PAUSED,s.state);
        s.focusChanged(AudioManager.AUDIOFOCUS_GAIN);idle(20);
        assertEquals(PlaybackState.STATE_PLAYING,s.state);
        s.pause(false);s.focusChanged(AudioManager.AUDIOFOCUS_GAIN);
        assertEquals(PlaybackState.STATE_PAUSED,s.state);
        s.step(1,false);idle(100);
        assertEquals("Горы",s.current.title);
        s.step(-1,false);idle(100);
        assertEquals("Море",s.current.title);
        idle(2000);s.halt();assertEquals(PlaybackState.STATE_STOPPED,s.state);
        assertTrue(settings(c).getLong("at/"+s.tracks.get(0).id,0)>0);
        s.onDestroy();
    }
    @Test public void activity(){
        add(settings(c),List.of(entry("Пробная запись",BOOK,"content://book/1")));
        DriveService s=service();
        ComponentName component=new ComponentName(c,"ru.volna.Car");
        Shadows.shadowOf(RuntimeEnvironment.getApplication()).setComponentNameAndServiceForBindService(component,
            s.onBind(new Intent(android.service.media.MediaBrowserService.SERVICE_INTERFACE)));
        try(var ctrl=Robolectric.buildActivity(DriveActivity.class).setup()){
            DriveActivity a=ctrl.get();
            assertTrue(a.start.isFocusable());assertEquals("Пуск",a.start.getText().toString());
            assertEquals("62:03",a.clock(3723000));
            idle(15);
            assertTrue(a.browser.isConnected());
            ctrl.pause().stop().restart().start().resume();
            assertTrue(a.started);
        }finally{s.onDestroy();}
    }
}
