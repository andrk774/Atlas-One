package ru.volna;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class CaptionBridge46Test {
    TimedText read(){return TimedText.parse("1\n00:00:00,100 --> 00:00:02,000\nHello\n\n2\n00:00:03,500 --> 00:00:05,000\nDay\n");}
    @Test public void bilingualDoesNotReplaceOriginalOrFillGaps(){
        CaptionBridge46 b=new CaptionBridge46();TimedText track=read();
        assertNull(b.take(track,50,1));assertNull(b.take(track,2000,1));
        CaptionBridge46.Ticket t=b.take(track,150,10);
        assertEquals(Arrays.asList("Hello","Day"),t.text);
        assertTrue(b.complete(t,track,Arrays.asList("Привет","День")));
        assertEquals("Привет",b.current(track,1234));assertEquals("Hello",track.current(1234));
        assertEquals("",b.current(track,2000));assertEquals("День",b.current(track,3500));
        assertEquals("",b.current(track,5001));b.invalidate(true);
        assertEquals("",b.current(track,150));
    }
    @Test public void ignoreReplacedTrackAndChangedOriginal(){
        CaptionBridge46 b=new CaptionBridge46();TimedText track=read();
        CaptionBridge46.Ticket t=b.take(track,150,1);
        List<String> values=Collections.singletonList("Привет");
        assertFalse(b.complete(t,read(),values));assertFalse(b.complete(t,track,new ArrayList<>()));
        track.lines.put(100L,"New");assertFalse(b.complete(t,track,values));
        t=b.take(track,150,1);b.invalidate(false);assertFalse(b.complete(t,track,values));
        assertEquals("",b.current(track,150));
    }
}
