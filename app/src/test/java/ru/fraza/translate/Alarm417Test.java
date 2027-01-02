package ru.fraza.translate;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public final class Alarm417Test {
    private static void check(String es, String en, String expected) {
        assertEquals(expected, Alarm417.fix(es, en));
        assertEquals(expected, Alarm417.fix(es, expected));
    }
    @Test public void forgottenAlarmAndResult() {
        check("Se me olvidó poner el despertador y me quedé dormido.",
                "I forgot to put the alarm and fell asleep.", "I forgot to set the alarm and overslept.");
        check("Ayer olvidé activar mi alarma, así que me quedé dormida!",
                "Yesterday I forgot to set my alarm, so I fell asleep!",
                "Yesterday I forgot to set my alarm, so I overslept!");
    }
    @Test public void literalSleepAndPlacedObject() {
        check("Olvidé poner la alarma y me quedé dormida en el sofá.",
                "I forgot to put the alarm and fell asleep on the couch.",
                "I forgot to set the alarm and fell asleep on the couch.");
        String placed = "I forgot to put the alarm clock on the nightstand.";
        check("Me olvidé de poner el despertador en la mesilla.", placed, placed);
        String noAlarm = "I fell asleep watching television.";
        check("Me quedé dormida viendo la televisión.", noAlarm, noAlarm);
    }
    @Test public void polarityAndSubjects() {
        String other = "He forgot to put the alarm and fell asleep.";
        check("Se le olvidó poner el despertador y se quedó dormido.", other, other);
        String neg = "I did not forget to set the alarm and fell asleep.";
        check("No olvidé poner la alarma y me quedé dormida.", neg, neg);
    }
}
