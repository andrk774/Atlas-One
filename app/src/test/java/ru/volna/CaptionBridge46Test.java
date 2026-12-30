package ru.volna;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class CaptionBridge46Test {
    @Test public void carriageReturnSeparatedLyricsAndCaptionsKeepTheirTiming(){
        TimedText lyrics=TimedText.parse("[00:01.50]One\r[00:02.00]Two");
        assertEquals("One",lyrics.current(1500));assertEquals("Two",lyrics.current(2000));
        TimedText subtitles=TimedText.parse("\ufeff1\r00:00:01,000 --> 00:00:02,000\rOne\r\r2\r00:00:02,000 --> 00:00:03,000\rTwo");
        assertEquals("One",subtitles.current(1999));assertEquals("Two",subtitles.current(2000));
        assertEquals("",subtitles.current(3000));
    }
    @Test public void previousEndCannotHideLaterCaption(){
        TimedText subtitles=TimedText.parse("1\n00:00:01,000 --> 00:00:05,000\nNew\n\n2\n00:00:00,100 --> 00:00:02,000\nOld");
        assertEquals("Old",subtitles.current(999));assertEquals("New",subtitles.current(1000));
        assertEquals("New",subtitles.current(2000));assertEquals("New",subtitles.current(4999));
        assertEquals("",subtitles.current(5000));
    }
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
