package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Venues415Test {
    private static final String EN = "eng_Latn", DE = "deu_Latn", ES = "spa_Latn";

    private static void check(String from, String to, String source, String result, String expected) {
        assertEquals(source, expected, Venues415.fix(from, to, source, result));
        assertEquals(source, expected, Venues415.fix(from, to, source, expected));
    }

    private static void keep(String from, String to, String source, String result) {
        check(from, to, source, result, result);
    }

    @Test public void retainMeetingTimeAndPlace() {
        check(EN, DE, "Let's meet outside the cinema half an hour before the film starts.",
                "Treffen wir uns eine halbe Stunde vor dem Film.",
                "Treffen wir uns eine halbe Stunde vor Filmbeginn vor dem Kino.");
        check(EN, DE, "Let’s meet outside the movie theater ten minutes before the movie begins!",
                "Lass uns zehn Minuten vor Filmbeginn treffen!",
                "Lass uns zehn Minuten vor Filmbeginn vor dem Kino treffen!");
        check(EN, DE, "We meet in front of the cinema before the movie.",
                "Wir treffen uns vor dem Film.", "Wir treffen uns vor dem Film vor dem Kino.");
        check(EN, DE, "Can we meet outside the cinema 20 minutes before the film begins?",
                "Können wir uns 20 Minuten treffen, bevor der Film beginnt?",
                "Können wir uns vor dem Kino treffen, 20 Minuten bevor der Film beginnt?");
        check(EN, DE, "Shall we meet outside the cinema before the film starts?",
                "Treffen wir uns, bevor der Film anfängt?", "Treffen wir uns vor dem Kino, bevor der Film anfängt?");
    }

    @Test public void keepOtherLocationsAndTimings() {
        String de = "Treffen wir uns vor dem Film.";
        String en = "Let's meet outside the cinema before the movie.";
        keep(EN, DE, "Let's meet inside the cinema before the movie.", de);
        keep(EN, DE, "Let's meet outside the cinema after the movie.", de);
        keep(EN, DE, "Let's meet outside the cinema an hour before the movie.", de);
        keep(EN, DE, "Let's meet outside the cinema before the movie. Really.", de);
        keep(EN, DE, en, "Treffen wir uns draußen vor dem Film.");
        keep(EN, DE, en, "Treffen wir uns vor dem Kino, bevor der Film beginnt.");
        keep(EN, DE, en, "Lass uns vor dem Film.");
        keep(ES, DE, en, de);
    }

    @Test public void retainBookingDetails() {
        check(ES, EN, "La mesa del fondo está reservada para seis personas.",
                "The bottom table is reserved for six people.", "The table at the back is reserved for six people.");
        check(ES, EN, "¿Están libres las mesas del fondo?", "Are the bottom tables free?",
                "Are the tables at the back free?");
        check(ES, EN, "Reservamos la mesa del fondo para cuatro a las ocho.",
                "We booked the bottom table for four at eight.", "We booked the table at the back for four at eight.");
    }

    @Test public void avoidAmbiguousTables() {
        String en = "The bottom table is free.";
        String es = "La mesa del fondo está libre.";
        keep(ES, EN, "La mesa de abajo está libre.", en);
        keep(ES, EN, "La mesa del fondo del salón está libre.", en);
        keep(ES, EN, "La mesa del fondo contiene los datos.", en);
        keep(ES, EN, "La mesa del fondo y otra mesa están libres.", en);
        keep(ES, EN, es, "The bottom tables are free.");
        keep(ES, EN, es, "The bottom table at the back is free.");
        keep(ES, EN, es, "The bottom table is free. Another table is occupied.");
        keep(ES, EN, es, "The rear table is free.");
        keep(ES, DE, es, en);
    }
}
