package ru.fraza.translate;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import static org.junit.Assert.*;

public class Routing418Test {
    private static void routes(String mode, String s, Boolean... expected) throws Exception {
        ArrayList<Boolean> models = new ArrayList<>();
        String out = Bilingual495.translate(s, mode, (direct, input) -> {
            models.add(direct);
            return input;
        }, new Bilingual495.Usage());
        assertEquals(s, out);
        assertEquals(s, Arrays.asList(expected), models);
    }

    @Test public void autoRoutesEachSentenceAndPreservesWhitespace() throws Exception {
        routes("auto","  Hello there.  Room 12 is free.   ",true,false);
        routes("auto","The pharmacy closes soon. We have cream left.",false,true);
        routes("auto","Hi!   How are you?\r\nRoom 2 is free.",true,true,false);
        routes("auto","Она дома.  Поезд в 12.",true,false);
    }
    @Test public void protectCodeQuotesAbbreviationsAndManualMode() throws Exception {
        routes("auto","See "+(char)96+"Run. Read."+(char)96+" here.",false);
        routes("auto","Hello. “Price 12”",false);
        routes("auto","Call Dr. Jones at 12.",false);
        routes("auto","Hello. Email guest@example.org",false);
        routes("opus","Hi. Check room 12.",true);
        routes("nllb","Hi. Check room 12.",false);
    }
    @Test public void keepOnlyVerifiedRecovery() throws Exception {
        String src="Ты снова забыл закрыть окно.";
        String first="You forgot to close the window.";
        Details411 check=Details411.missing(src, first);
        assertNotNull(check);
        assertTrue(check.prefer(src,first,"You forgot to close the window again."));
        assertFalse(check.prefer(src,first,"You forgot to close the door again."));
        assertFalse(check.prefer(src,first,"You did not close the window again."));
        assertNull(Details411.missing("Again?","Что?"));
        assertNull(Details411.missing("A train arrived last night.","Поезд пришёл прошлой ночью."));
        assertNull(Details411.missing("Last night it rained.","Прошлой ночью шёл дождь."));
    }
    @Test public void lastServiceIsNotElectricity() throws Exception {
        String s="Я успела на последнюю электричку.";
        String a="I caught the last electrician.";
        Details411 check=Details411.missing(s,a);
        assertNotNull(check);
        assertTrue(check.prefer(s,a,"I caught the last train."));
        assertFalse(check.prefer(s,a,"I caught the train."));
        assertFalse(check.prefer(s,a,"I caught the last bus."));
    }
    @Test public void dashOnlyBetweenWords() {
        assertEquals("Mañana - si hace sol - iremos.",
                Inference48.normalizeWordDashes("Mañana — si hace sol – iremos."));
        assertEquals("Потом\u00a0-\u00a0домой",Inference48.normalizeWordDashes("Потом\u00a0—\u00a0домой"));
        for(String s:new String[]{"A–B","-5 – 12","С 4 — до 7","— Hello","v1–v2","2024–2026","10 – 12 kg"})
            assertEquals(s,Inference48.normalizeWordDashes(s));
    }
    @Test public void passingByIsConditional() {
        assertEquals("If you walk past the bakery, call me.",Context418.fix(
                "Если будешь проходить мимо пекарни, позвони мне.","If you're gonna walk past the bakery, call me."));
    }
}
