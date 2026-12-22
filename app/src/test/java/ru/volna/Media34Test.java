package ru.volna;

import java.io.ByteArrayInputStream;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class Media34Test {
    @Test public void failedStartCannotReplacePreviousPosition(){
        assertFalse(Player.saveable(false,false,8000,8000000));
        assertFalse(Player.saveable(true,true,9000,8000000));
        assertFalse(Player.saveable(true,false,0,8000000));
        assertTrue(Player.saveable(true,false,9000,8000000));
    }
    @Test public void relativeNamesCannotEscapeTree(){
        assertEquals(Arrays.asList("CD 1","Song 01.mp3"),LocalPlaylist.parts("./CD 1/Song 01.mp3"));
        assertTrue(LocalPlaylist.parts("../../outside").isEmpty());
        assertTrue(LocalPlaylist.parts("https://example.org").isEmpty());
    }
    @Test public void guideKeepsLastDescription()throws Exception{
        String start="<programme channel='1' start='202603030800 UTC' stop='202603030900 UTC'><title>Наука</title><desc>";
        String xml="<tv>"+start+"old</desc></programme>"+start+"new</desc></programme></tv>";
        Guide guide=Guide.read(new ByteArrayInputStream(xml.getBytes("UTF-8")),Guide.stamp("202603030800 UTC"));
        assertEquals(1,guide.schedules.get("1").size());
        assertEquals("new",guide.schedules.get("1").get(0).description);
    }
    @Test public void stableNoiseDoesNotTriggerBeat(){
        BeatMeter detector=new BeatMeter();detector.calibrate();
        short[] frame=new short[640];Arrays.fill(frame,(short)3000);
        for(int i=0;i<40;i++)assertFalse(detector.update(frame,frame.length,i*40));
        Arrays.fill(frame,(short)16000);
        assertTrue(detector.update(frame,frame.length,1700));
    }
    @Test public void consumptionAndSpace(){
        assertArrayEquals(new double[]{90,18},LightTools.watts(5,60,.3,5),.0001);
        assertThrows(IllegalArgumentException.class,()->LightTools.watts(5,60,.3,0));
        assertEquals(1975,Dvr.estimate(4000,3600000));
        assertEquals("Artist",MediaIndex.standard("Artist (Deluxe Edition)"));
        assertEquals("film",SeriesLanguage.series("Film S01E01.mkv"));
    }
}
