package ru.reliz;
import org.junit.Test;
import static org.junit.Assert.*;
public class Filters36Test {
    @Test public void reasonsAndDefault(){
        assertEquals("",Main.excluded("debug.apk",10,0));
        assertFalse(Main.excluded("debug.apk",10,1).isEmpty());
        assertFalse(Main.excluded("foo-debug-arm64.apk",0,2).isEmpty());
        assertFalse(Main.excluded("foo_x86.apk",30,3).isEmpty());
        assertFalse(Main.excluded("unknown.apk",20,3).isEmpty());
        assertEquals("",Main.excluded("universal.apk",10,3));
        assertEquals("",Main.excluded("debugger-arm64.apk",0,1));
    }
}
