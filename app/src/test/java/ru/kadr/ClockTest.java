package ru.kadr;
import org.junit.Test;
import static org.junit.Assert.*;
public class ClockTest {
    @Test public void resumeBalancesOnlySmallGapsAndAccountsForStartup(){
        assertEquals(0,RecordingCheck.resumeCorrection(1140,44100,120,882));
        assertEquals(882,RecordingCheck.resumeCorrection(1160,44100,120,882));
        assertEquals(-441,RecordingCheck.resumeCorrection(1130,44100,120,882));
        assertEquals(0,RecordingCheck.resumeCorrection(9999,44100,120,882));
        String report=RecordingCheck.offsets(5000000,5100000,100000,75000);
        assertTrue(report.contains("-25"));assertTrue(report.contains("+75"));
    }
    @Test public void separateStartAndEndSkew(){
        assertEquals("",RecordingCheck.timing(5000000,5000000,0,12000,true,true));
        assertTrue(RecordingCheck.timing(5000000,5000000,0,210000,true,true).contains("позже"));
        assertTrue(RecordingCheck.timing(5000000,5000000,202000,0,true,true).contains("раньше"));
        assertTrue(RecordingCheck.timing(5000000,5270000,0,80000,true,true).contains("350"));
        assertEquals("",RecordingCheck.timing(5000000,-1,0,-1,false,true));
        assertFalse(RecordingCheck.timing(5000000,5000000,0,-1,true,true).isEmpty());
    }
    @Test public void projectionUsesRecordedDuration(){
        assertTrue(RecordingCheck.summary(1048576,4000000,100).contains("900 МиБ"));
        assertFalse(RecordingCheck.summary(1048576,5000000,4).contains("МиБ"));
        assertFalse(RecordingCheck.summary(1048576,-1,55).contains("МиБ"));
    }
    @Test public void firstAudioBuffer(){
        assertEquals(0,RecordingCheck.delayMs(17000,882));
        assertEquals(240,RecordingCheck.delayMs(260000,882));
        assertEquals(0,RecordingCheck.delayMs(-1234,882));
    }
    @Test public void offsetBeforeDrift(){
        String filter=RecordingCheck.filter(88200L*5,5250000,250);
        assertEquals("adelay=250",filter);
        assertEquals("atempo=1.01,adelay=250",RecordingCheck.filter(89082L*5,5250000,250));
        assertEquals("anull",RecordingCheck.filter(88200L*5,5000000,0));
        assertEquals("anull",RecordingCheck.filter(88200L*5,9000000,0));
        assertEquals("anull",RecordingCheck.filter(0,-1,0));
    }
}
