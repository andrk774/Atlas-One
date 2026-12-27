package ru.atlas.one;

import org.junit.Test;
import static org.junit.Assert.*;

public class LauncherFlow431Test {
    @Test public void humanWifiSpelling(){
        for(String q:new String[]{"Wi‑Fi","wi–fi","Wi‑Fi DNS","вай-фай","ВАЙ‑ФАЙ","вай фай"}){
            assertTrue(q,Section.WIFI.matches(q));assertTrue(q,QuickAction.WIFI.matches(q));
        }
        assertFalse(Section.WIFI.matches("Wi‑Fi калькулятор"));
        assertFalse(QuickAction.WIFI.matches("Wi‑Fi калькулятор"));
    }
    @Test public void commonPastedLabels(){
        assertTrue(QuickAction.JAVA.matches("Java‑центр"));
        assertTrue(QuickAction.HASH.matches("SHA–256"));
        assertTrue(Section.KNOWLEDGE.matches("Атлас Знания"));
        assertTrue(Section.LAB.matches("llama.cpp"));
        assertTrue(Section.LAB.matches(".net"));
    }
}
