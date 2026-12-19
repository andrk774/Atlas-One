package ru.kadr;
import org.junit.Test;
import static org.junit.Assert.*;
public class BudgetTest {
    @Test public void moderate(){
        assertEquals(1,RecordingCheck.pressure(30,100,5000000));
        assertArrayEquals(new int[]{720,1280,24,3000000},RecordingCheck.budget(1080,1920,30,8000000,1));
    }
    @Test public void slow(){
        assertEquals(2,RecordingCheck.pressure(24,5,5000000));
        assertArrayEquals(new int[]{848,480,15,1500000},RecordingCheck.budget(1920,1080,60,8000000,2));
        assertEquals(-1,RecordingCheck.pressure(24,0,5000000));
        assertEquals(-1,RecordingCheck.pressure(24,1,100000));
        assertEquals(0,RecordingCheck.pressure(24,120,5000000));
    }
}
