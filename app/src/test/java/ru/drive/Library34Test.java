package ru.drive;

import android.content.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static ru.drive.Library.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class Library34Test {
    @Test public void sameGuidKeepsProgressAfterUrlChange()throws Exception{
        Context c=RuntimeEnvironment.getApplication();
        SharedPreferences prefs=settings(c);
        String rss="<rss><channel><item><guid>ep5</guid><enclosure url='https://example.org/first.mp3'/></item></channel></rss>";
        add(prefs,parse(rss.getBytes("UTF-8"),"pod"));
        Track old=read(c).get(0);
        prefs.edit().putLong("at/"+old.id,5678).apply();
        add(prefs,parse(rss.replace("first","second").getBytes("UTF-8"),"pod"));
        List<Track> items=read(c);
        assertEquals(1,items.size());
        assertEquals("https://example.org/second.mp3",items.get(0).source);
        assertEquals(5678,prefs.getLong("at/"+items.get(0).id,0));
    }
    @Test public void chapterNumberAndTripOrder()throws Exception{
        assertTrue(chapterOrder("Глава 2","Глава 10")<0);
        assertTrue(compact("Книга "+"a".repeat(160)+" Глава 19",44).endsWith("Глава 19"));
        Track a=new Track("1",BOOK,"content://a",null,-1),b=new Track("2",BOOK,"content://b",null,-1);
        assertEquals(Arrays.asList(b,a),DriveService.tripTracks(Arrays.asList(a,b),"[\""+b.id+"\",\""+a.id+"\"]"));
    }
    @Test public void upperCaseAudioMimeAndPaddedAddressAreAccepted()throws Exception{
        String rss="<rss><channel><item><title>Podcast</title><enclosure type='Audio/MPEG' url=' https://example.org/episode.mp3 '/></item></channel></rss>";
        assertEquals("https://example.org/episode.mp3",parse(rss.getBytes("UTF-8")).get(0).getString(2));
        assertFalse(link("https://example.org:99999/show"));
        assertFalse(link("https://example.org:0/show"));
    }
}
