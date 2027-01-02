package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class WeeklyOpening48Test {
    @Test public void recurringClosures() {
        assertEquals("The bakery around the corner is closed on Mondays.", WeeklyOpening.fix(
                "der bäcker um die ecke hat montags geschlossen.", "The baker around the corner closed Monday."));
        String[] days = {"montags", "dienstags", "mittwochs", "donnerstags", "freitags", "samstags", "sonntags"};
        String[] english = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"};
        for (int i = 0; i < days.length; i++) {
            String source = "die apotheke ist " + days[i] + " geschlossen.";
            String fixed = "The pharmacy is closed on " + english[i] + "s.";
            assertEquals(fixed, WeeklyOpening.fix(source, "The pharmacy was closed on " + english[i] + "."));
            assertEquals(fixed, WeeklyOpening.fix(source, fixed));
        }
    }

    @Test public void oneOffClosuresAndExceptions() {
        String output = "The shop closed Monday.";
        for (String source : new String[]{
                "der laden hat am montag geschlossen.", "der laden hat letzten montag geschlossen.",
                "der laden ist nur diesen montag geschlossen.", "der laden hat montags nicht geschlossen.",
                "der laden hat montags wegen renovierung geschlossen.", "der laden war montags geschlossen.",
                "der laden hat montags und dienstags geschlossen.", "der laden hat montags geöffnet.",
                "der laden hat dienstags geschlossen.", "der kunde hat montags geschlossen."})
            assertEquals(source, output, WeeklyOpening.fix(source, output));
    }

    @Test public void mismatchedOrAlreadyCorrectEnglish() {
        String source = "das museum hat freitags geschlossen.";
        for (String result : new String[]{
                "The museum closed last Friday.", "The museum closed Friday at noon.",
                "The museum is open Friday.", "The museum isn't closed Friday.",
                "The museum is closed every Friday.", "The museum is closed on Fridays.",
                "The museum closed Sunday.", "The library closed Friday.",
                "The museum around the corner closed Friday.", "The museum closed Friday?"})
            assertEquals(result, result, WeeklyOpening.fix(source, result));
    }
}
