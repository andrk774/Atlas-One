package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.regex.Matcher;

public class Inference496Test {
    @Test public void restoreRequiresEveryProtectedSpanExactlyOnce(){
        Inference48.Slots s=new Inference48.Slots();
        assertEquals("Use Q701 and Q702",s.hide("Use {name} and %1$s"));
        assertEquals("Здесь %1$s и {name}",s.restore("Здесь Q702 и Q701"));
        assertNull(s.restore("Q701"));
        assertNull(s.restore("Q701 Q702 Q701"));
        assertNull(new Inference48.Slots().hide("Q701 {name}"));
        assertNull(new Inference48.Slots().hide("{name}"));
        assertNull(new Inference48.Slots().hide("https://example.org/{name}"));
    }
    @Test public void genitiveClockAndNegation(){
        assertEquals("до 9:30",Bilingual495.numericClock("до половины десятого"));
        assertEquals("до половины первого этажа",Bilingual495.numericClock("до половины первого этажа"));
        assertEquals("с 6:15",Bilingual495.numericClock("с четверти седьмого"));
        assertFalse(Meaning494.reversed("eng_Latn","rus_Cyrl","None of the shops sell stamps.","Ни один магазин не продаёт марки."));
    }
    @Test public void amountsAndClockContext(){
        assertEquals("купюру в £20",Quantity494.spoken("купюру в двадцать фунтов","rus_Cyrl","eng_Latn"));
        assertEquals("вес в 20 фунтов",Quantity494.spoken("вес в двадцать фунтов","rus_Cyrl","eng_Latn"));
        assertEquals("by 18:00 tonight.",Inference48.preserveTime("к 18:00.","by 6:00 tonight."));
        assertEquals("by 6:00 AM",Inference48.preserveTime("к 18:00.","by 6:00 AM"));
        assertEquals("Hold the ladder.",Bilingual495.context("Придержи лестницу.","Hold the stairs."));
        assertEquals("Hold the stairs.",Bilingual495.context("Покажи лестницу.","Hold the stairs."));
    }
    @Test public void literalsWithinSentences() {
        Matcher m=Inference48.LITERAL.matcher("Set `a = 2 * b` for {count} files in %1$s.");
        for(String expected:new String[]{"`a = 2 * b`","{count}","%1$s"}){
            assertTrue(m.find());
            assertEquals(expected,m.group());
        }
        assertFalse(m.find());
        assertFalse(Inference48.LITERAL.matcher("50% less {this is text}").find());
    }
    @Test public void shortForwardSearchStaysBounded(){
        String en="eng_Latn",es="spa_Latn";
        assertTrue(Inference48.compare("auto",en,es,"How are you?",5));
        assertFalse(Inference48.compare("auto",en,es,"Flight 20",4));
        assertFalse(Inference48.compare("auto",en,es,"Test",33));
        assertFalse(Inference48.compare("fast",en,es,"How are you?",5));
        assertFalse(Inference48.compare("auto",en,"rus_Cyrl","Good morning.",4));
        assertTrue(Inference48.compare("auto",es,en,"Hay 5.",3));
        assertTrue(Inference48.compare("beam",en,es,"Flight 20",4));
    }
    @Test public void numbersDoNotLoseValue(){
        assertEquals("after 15 minutes",Quantity494.spoken("after fifteen minutes","eng_Latn","rus_Cyrl"));
        assertEquals("через 15 минут",Quantity494.spoken("через пятнадцать минут","rus_Cyrl","eng_Latn"));
        assertEquals("в 20 фунтов",Quantity494.spoken("в двадцать фунтов","rus_Cyrl","eng_Latn"));
        assertEquals("к 18:00",Quantity494.spoken("к шести вечера","rus_Cyrl","eng_Latn"));
        for(String s:new String[]{"a hundred and fifteen minutes","two hundred twenty pounds","one point fifteen seconds","twenty-five minutes","five to ten minutes","five hours","a half hour","twenty thousand dollars"})
            assertEquals(s, s,Quantity494.spoken(s,"eng_Latn","rus_Cyrl"));
        for(String s:new String[]{"сто двадцать рублей","минус пятнадцать минут","по шести вечерам"})
            assertEquals(s, s,Quantity494.spoken(s,"rus_Cyrl","eng_Latn"));
        assertEquals("fifteen minutes",Quantity494.spoken("fifteen minutes","fra_Latn","eng_Latn"));
        assertEquals("ten dollars",Quantity494.spoken("ten dollars","eng_Latn","spa_Latn"));
        assertEquals("15 minutes",Quantity494.spoken("fifteen minutes","eng_Latn","spa_Latn"));
        assertTrue(Inference48.distorted("15 minutes","50 минут"));
    }
}
