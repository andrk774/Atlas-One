package ru.paket;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class Compare24Test {
    @Test public void diff(){
        assertEquals(Collections.singleton("b"),Main.only(new String[]{"a","b","b"},new String[]{"a","c"}));
        assertTrue(Main.only(null,new String[]{"a"}).isEmpty());
    }
}
