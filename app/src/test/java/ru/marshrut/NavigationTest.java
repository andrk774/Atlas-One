package ru.marshrut;
import org.junit.Test;
import static org.junit.Assert.*;
public class NavigationTest {
    @Test public void accuracy(){
        assertTrue(Navigator.arrived(9,5));assertFalse(Navigator.arrived(10,100));assertFalse(Navigator.arrived(1,0));assertFalse(Navigator.arrived(40,5));
    }
}
