package ru.kadr;
import org.junit.Test;
import static org.junit.Assert.*;

public class Sync33Test {
    @Test public void bothEndpointsUseOneHundredMillisecondsEvenAfterHalfAnHour(){
        long video=1800000000L;
        assertEquals("",RecordingCheck.timing(video,video,0,100000,true,true));
        assertEquals("",RecordingCheck.timing(video,video-200000,0,100000,true,true));
        assertFalse(RecordingCheck.timing(video,video+51000,0,50000,true,true).isEmpty());
        assertFalse(RecordingCheck.timing(video,video-51000,50000,0,true,true).isEmpty());
        assertFalse(RecordingCheck.timing(video,video-100000,0,101000,true,true).isEmpty());
    }
}
