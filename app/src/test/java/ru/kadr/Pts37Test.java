package ru.kadr;
import org.junit.Test;
import static org.junit.Assert.*;
public class Pts37Test {
    @Test public void timeline(){
        RecordingCheck.Pts pts=new RecordingCheck.Pts();
        for(long p:new long[]{0,33333,33333,21000,99999,-1})pts.add(p);
        assertEquals(1,pts.back);assertEquals(1,pts.duplicates);assertEquals(5,pts.count);
        assertEquals(0,pts.start);assertEquals(99999,pts.last);
    }
}
