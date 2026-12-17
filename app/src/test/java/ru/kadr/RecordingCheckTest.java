package ru.kadr;
import org.junit.Test;
import static org.junit.Assert.*;
public class RecordingCheckTest {
    @Test public void requireRealFrames(){
        assertFalse(RecordingCheck.warning(0,0,false,true).isEmpty());
        assertFalse(RecordingCheck.warning(1000000,0,false,false).isEmpty());
        assertTrue(RecordingCheck.warning(1000000,0,false,true).isEmpty());
    }
    @Test public void checkAudioOnlyIfRequested(){
        assertTrue(RecordingCheck.warning(1000000,-1,true,true).contains("Нет звуковой"));
        assertEquals("",RecordingCheck.warning(1000000,900000,true,true));
        assertTrue(RecordingCheck.warning(2000000,1400000,true,true).contains("600"));
    }
    @Test public void correctMinorDriftOnly(){
        assertEquals(1.01,RecordingCheck.tempo(89082,1000000),.0001);
        assertEquals(1,RecordingCheck.tempo(44100,1000000),0);
        assertEquals(1,RecordingCheck.tempo(88200,-1),0);
    }
}
