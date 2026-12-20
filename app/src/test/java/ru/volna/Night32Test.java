package ru.volna;
import org.junit.Test;
import static org.junit.Assert.*;
public class Night32Test {
    @Test public void hours(){
        assertEquals(10,Rhythm.brightness(22,10));assertEquals(10,Rhythm.brightness(6,10));
        assertEquals(45,Rhythm.brightness(7,10));assertEquals(45,Rhythm.brightness(21,10));
        assertEquals(45,Rhythm.brightness(0,100));
    }
}
