package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.*;

public class Journey416Test {
    @Test public void approximateMinutesKeepMagnitudeAndPunctuation() {
        assertEquals("Я буду у главного входа примерно через 15 минут.",
                Journey416.prepare("Я буду у главного входа минут через пятнадцать."));
        assertEquals("Примерно через 5 минут?", Journey416.prepare("Минут через пять?"));
        assertEquals("Буду примерно через 20 минут!", Journey416.prepare("Буду через минут двадцать!"));
        assertEquals("Встретимся примерно через 30 минут", Journey416.prepare("Встретимся минут через тридцать"));
        assertEquals("Примерно через 50 минут", Journey416.prepare("Минут через пятьдесят"));
    }
    @Test public void skipRangesLiteralsAndConflicts() {
        for (String s : new String[]{"Это не минут через десять.", "Минут через десять-пятнадцать.",
                "Минут через двадцать пять.", "Ровно через пятнадцать минут.", "«Минут через пять»",
                "Буду примерно через 10 минут.", "В 10 часов или минут через пять?"})
            assertEquals(s, Journey416.prepare(s));
    }
    @Test public void transfersRequireBothTripAndQuestion() {
        String bad = "Does this bus go to the train station or do we need to move in?";
        String src = "Этот автобус идёт до вокзала или нужно пересаживаться?";
        String ok = "Does this bus go to the train station or do we need to transfer?";
        assertEquals(ok, Journey416.fix(src, bad));
        assertEquals(ok, Journey416.fix(src, ok));
        assertEquals(bad, Journey416.fix("Этот автобус здесь или нужно переезжать?", bad));
        assertEquals("Is this the house or do we need to move in?",
                Journey416.fix(src, "Is this the house or do we need to move in?"));
        assertEquals("Is this train direct or should I transfer?",
                Journey416.fix("Этот поезд прямой или мне надо пересесть?", "Is this train direct or should I change seats?"));
    }
    @Test public void trailingAgreementQuestionPreservesApproximation() {
        assertEquals("Приеду примерно через 20 минут, ладно?",
                Journey416.prepare("Приеду минут через двадцать, ладно?"));
        assertEquals("Я буду примерно через 10 минут, договорились?",
                Journey416.prepare("Я буду через минут десять, договорились?"));
        for (String s : new String[]{"Буду через минут десять, а может, пятнадцать.",
                "Буду минут через двадцать, хорошо бы раньше.", "Не раньше чем минут через пять, ладно?"})
            assertEquals(s, Journey416.prepare(s));
    }
}
