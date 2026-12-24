package ru.torrent;
import org.junit.Test;
import static org.junit.Assert.*;
public class Reason37Test {
    @Test public void distinctReasons(){
        assertTrue(Engine.reason(false,false,1,0,0).contains("magnet"));
        assertTrue(Engine.reason(true,true,0,0,0).startsWith("Проверка"));
        assertTrue(Engine.reason(true,false,0,0,0).contains("трекеры"));
        assertTrue(Engine.reason(true,false,1,0,0).contains("сидов"));
        assertEquals("Загрузка",Engine.reason(true,false,1,0,1L<<33));
    }
}
