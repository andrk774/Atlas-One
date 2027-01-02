package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Temporal414Test {
    private static void unchanged(String source, String result) {
        assertEquals(result, Temporal414.fix(source, result));
    }

    @Test public void restoresYesterdayInDativePhrases() {
        String source = "Could you send me the photos from yesterday's hike?";
        String fixed = "Könnten Sie mir die Fotos von der gestrigen Wanderung schicken?";
        assertEquals(fixed, Temporal414.fix(source, "Könnten Sie mir die Fotos von der Wanderung schicken?"));
        unchanged(source, fixed);
        assertEquals("Hier sind die Videos vom gestrigen Konzert.", Temporal414.fix(
                "Here are the videos from yesterday’s concert.", "Hier sind die Videos vom Konzert."));
        assertEquals("Kannst du das Protokoll von der gestrigen Sitzung teilen?", Temporal414.fix(
                "Can you share the minutes from yesterday's meeting?", "Kannst du das Protokoll von der Sitzung teilen?"));
    }

    @Test public void leavesUnrelatedOrAlreadyDatedPhrasesAlone() {
        String source = "Here are the photos from yesterday's trip.";
        unchanged(source, "Hier sind die Fotos vom Ausflug gestern.");
        unchanged(source, "Hier sind die Fotos von gestern.");
        unchanged(source, "Das sind die Fotos vom Ausflug. Hier ist der Rest.");
        unchanged(source, "Hier sind die Fotos von der Kamera.");
        unchanged("Yesterday I saw photos from the trip.", "Ich sah Fotos vom Ausflug.");
        unchanged("Here are the photos from yesterday's trip and the concert.", "Hier sind die Fotos vom Konzert.");
    }

    @Test public void restoresRecurringHoursAndStreetLocation() {
        String source = "The bakery across the street is closed on Mondays.";
        String fixed = "Die Bäckerei auf der anderen Straßenseite ist montags geschlossen.";
        assertEquals(fixed, Temporal414.fix(source, "Die Bäckerei gegenüber ist am Montag geschlossen."));
        unchanged(source, fixed);
        assertEquals("Das Museum hat mittwochs geöffnet!", Temporal414.fix(
                "The museum is open on Wednesdays!", "Das Museum hat am Mittwoch geöffnet!"));
        assertEquals("Unsere Bibliothek nebenan bleibt sonntags geschlossen.", Temporal414.fix(
                "Our library next door remains closed every Sunday.", "Unsere Bibliothek nebenan bleibt am Sonntag geschlossen."));
    }

    @Test public void leavesOneOffOrConflictingSchedulesAlone() {
        String result = "Der Laden ist am Freitag offen.";
        unchanged("The shop is open on Friday.", result);
        unchanged("The shop is open on Saturdays.", result);
        unchanged("The shop is closed on Fridays.", result);
        unchanged("The shop is open on Fridays and Saturdays.", result);
        unchanged("The shop is open on Fridays.", "Der Laden ist am Freitag und am Samstag offen.");
        unchanged("The shop is open on Fridays.", "Der Laden ist jeden Freitag offen.");
    }
}
