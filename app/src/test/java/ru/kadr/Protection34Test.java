package ru.kadr;

import android.content.Intent;
import android.graphics.Bitmap;
import android.media.MediaFormat;
import java.io.File;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowMediaExtractor;
import org.robolectric.shadows.ShadowMediaMetadataRetriever;
import org.robolectric.shadows.util.DataSource;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class Protection34Test {
    @Test public void splitRecordingMovesMomentsToLocalTimeOfSavedPart()throws Exception{
        Capture c=Robolectric.buildService(Capture.class).create().get();
        c.temp=File.createTempFile("capture-",".part",c.getFilesDir());
        c.result=new File(c.getFilesDir(),"Kadr-100.mp4");
        File second=File.createTempFile("capture-",".part",c.getFilesDir());
        c.parts.add(second);c.boundaries.add(5100L);
        for(File file:new File[]{c.temp,second}){
            DataSource src=DataSource.toDataSource(file.getPath());
            MediaFormat format=MediaFormat.createVideoFormat("video/avc",320,240);
            format.setLong(MediaFormat.KEY_DURATION,5000000);
            ShadowMediaExtractor.addTrack(src,format,new byte[]{1});
            for(long t:new long[]{0,2500000,4950000})
                ShadowMediaMetadataRetriever.addScaledFrame(src,t,160,160,Bitmap.createBitmap(160,160,Bitmap.Config.ARGB_8888));
        }
        android.content.SharedPreferences marks=c.getSharedPreferences("moments",0);
        marks.edit().putStringSet(c.result.getName(),new HashSet<>(Arrays.asList("4999","5000","7250"))).apply();
        String report=c.publishParts(true);
        assertTrue(report,report.contains("1 из 1"));
        assertEquals(Collections.singleton("4999"),marks.getStringSet(c.result.getName(),null));
        assertEquals(new HashSet<>(Arrays.asList("0","2250")),marks.getStringSet("Kadr-101.mp4",null));
    }
    @Test public void commandWithoutSessionCannotMarkCurrentRecording(){
        Capture c=Robolectric.buildService(Capture.class).create().get();
        c.result=new java.io.File(c.getFilesDir(),"Kadr-123.mp4");
        android.content.SharedPreferences marks=c.getSharedPreferences("moments",0);
        Capture.running=Capture.started=true;
        try{
            c.onStartCommand(new Intent(c,Capture.class).setAction("moment"),0,1);
            assertFalse(marks.contains(c.result.getName()));
            c.onStartCommand(Capture.command(c,"moment"),0,2);
            assertTrue(marks.contains(c.result.getName()));
        }finally{Capture.running=Capture.started=false;c.onDestroy();}
    }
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
