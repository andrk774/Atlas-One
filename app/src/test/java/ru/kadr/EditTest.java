package ru.kadr;
import java.io.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class EditTest{
    @Test public void cuts()throws Exception{
        assertTrue(Timeline.cuts("1-2 4-5",8,true).endsWith("concat=n=3:v=1:a=1"));
        assertFalse(Timeline.cuts("1-2",4,false).contains("atrim"));
        assertThrows(IOException.class,()->Timeline.cuts("1-3 2-4",6,true));
        assertThrows(IOException.class,()->Timeline.cuts("0-6",6,false));
    }
    @Test public void timedMask()throws Exception{
        assertTrue(Timeline.mask("0 0 0 80 24\n2 1 3 64 40",4).contains("between(t,2.000,4.000)"));
        assertThrows(IOException.class,()->Timeline.mask("0 0 0 80 0",4));
        assertThrows(IOException.class,()->Timeline.mask("3 1 1 80 24\n2 1 3 64 40",4));
    }
}
