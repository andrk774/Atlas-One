package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class German414Test {
    private static String de(String en, String out) {
        return German414.correct("eng_Latn", "deu_Latn", en, out);
    }

    private static void unchanged(String en, String out) {
        assertEquals(out, de(en, out));
    }

    @Test public void restoresExitAndRetainsRequest() {
        String en = "Could you tell me where to get off for the zoo?";
        String expected = "Können Sie mir sagen, wo ich aussteigen muss, um zum Zoo zu kommen?";
        assertEquals(expected, de(en, "Können Sie mir sagen, wo ich zum Zoo komme?"));
        unchanged(en, expected);
        assertEquals("Können Sie mir sagen, wo ich aussteigen muss, um zum Museum zu kommen?",
                de("Could you tell me where to get off for the museum?", "Können Sie mir sagen, wo ich zum Museum komme?"));
        assertEquals("Können Sie mir sagen, wo ich aussteigen muss, um zum Bahnhof zu kommen?",
                de("Can you tell me where to get off for the station?", "Können Sie mir sagen, wo ich zum Bahnhof komme?"));
        assertEquals("Kannst du uns bitte sagen, wo wir aussteigen müssen, um zur Bibliothek zu kommen?",
                de("Can you please tell us where to get off the bus for the library?",
                        "Kannst du uns bitte sagen, wie wir zur Bibliothek gelangen?"));
        assertEquals("Können Sie mir sagen, wo wir aussteigen sollen, um zum Museum zu kommen?",
                de("Can you tell me where we should get off for the museum?",
                        "Können Sie mir sagen, wo wir zum Museum kommen?"));
    }

    @Test public void handlesDirectQuestionsAndInflection() {
        assertEquals("Wo muss ich aussteigen, um zum Flughafen zu kommen?",
                de("Where do I get off for the airport?", "Wo komme ich zum Flughafen?"));
        assertEquals("Wo sollen wir aussteigen, um zur Innenstadt zu kommen?",
                de("Where should we get off for the city centre?", "Wie kommen wir zur Innenstadt?"));
        assertEquals("Wo kann ich aussteigen, um zum Bahnhof zu kommen?",
                de("Where can I get off the tram to get to the station?", "Wo gelange ich zum Bahnhof?"));
    }

    @Test public void avoidsGuessingRolesOrDestinations() {
        String en = "Where do I get off for the airport?";
        unchanged(en, "Wo kommen wir zum Flughafen?");
        unchanged(en, "Wo komme ich zum Bahnhof?");
        unchanged(en, "Wo komme ich zum Flughafen Berlin?");
        unchanged("Could you tell us where to get off for the zoo?", "Können Sie mir sagen, wo ich zum Zoo komme?");
        unchanged("Where do we get off for the station?", "Wo komme ich zum Bahnhof?");
        unchanged("Where do I get off for the museum and the zoo?", "Wo komme ich zum Museum?");
        unchanged("Where should we get off for the city center?", "Wo sollen wir zum Stadtzentrum aussteigen?");
    }

    @Test public void ignoresOtherSensesAndLanguages() {
        String out = "Wo komme ich zum Zoo?";
        unchanged("Where do I get a bus for the zoo?", out);
        unchanged("Where do I get off work for the zoo?", out);
        unchanged("Where do I get off the phone for the zoo?", out);
        unchanged("Where do I get off for the zoo? Can I walk?", out);
        String en = "Where do I get off for the zoo?";
        assertEquals(out, German414.correct("fra_Latn", "deu_Latn", en, out));
        assertEquals(out, German414.correct("eng_Latn", "nld_Latn", en, out));
    }

    @Test public void usesIdiomaticAdverbWithSeparableVerb() {
        String en = "My son has trouble falling asleep when it's still light outside.";
        String expected = "Mein Sohn schläft schwer ein, wenn es draußen noch hell ist.";
        assertEquals(expected, de(en, "Mein Sohn schläft schwierig ein, wenn es draußen noch hell ist."));
        unchanged(en, expected);
        assertEquals("Wir schlafen oft schwer ein.", de("We have difficulty falling asleep.", "Wir schlafen oft schwierig ein."));
        assertEquals("Unser Kind schläft schwer ein.",
                de("Our child finds it difficult to fall asleep.", "Unser Kind schläft schwierig ein."));
        assertEquals("Sie schlief schwer ein.", de("She struggled to fall asleep.", "Sie schlief schwierig ein."));
    }

    @Test public void preservesTimeAndConditionWithInfinitive() {
        assertEquals("Ich habe Schwierigkeiten, nach der Arbeit einzuschlafen.",
                de("I have trouble falling asleep after work.", "Ich habe Schwierigkeiten nach der Arbeit ins Schlafengehen zu fallen."));
        assertEquals("Die Kinder haben Schwierigkeiten, einzuschlafen, wenn es laut ist.",
                de("The kids have trouble falling asleep when it's noisy.", "Die Kinder haben Schwierigkeiten zu schlafen, wenn es laut ist."));
        unchanged("He has trouble falling asleep without music.", "Er hat Schwierigkeiten, ohne Musik einzuschlafen.");
        assertEquals("Meine Tochter hat Schwierigkeiten, nachts einzuschlafen.", de("My daughter has trouble falling asleep at night.", "Meine Tochter hat Schwierigkeiten, nachts einschlafen zu können."));
        unchanged("The kids have trouble sleeping.", "Die Kinder haben Schwierigkeiten zu schlafen.");
        unchanged("I have trouble falling asleep and staying asleep.", "Ich habe Schwierigkeiten zu schlafen.");
        unchanged("My daughter has trouble falling asleep.", "Mein Sohn schläft schwierig ein.");
        unchanged("My brother has trouble falling asleep.", "Sein Bruder schläft schwierig ein.");
        unchanged("I have trouble falling asleep.", "Sie hat Schwierigkeiten zu schlafen.");
        unchanged("I have no trouble falling asleep.", "Ich habe Schwierigkeiten zu schlafen.");
    }

    @Test public void handlesStopQuestionsWithoutInventingAnExitElsewhere() {
        assertEquals("An welcher Haltestelle soll ich aussteigen, um zum Krankenhaus zu kommen?",
                de("Which stop should I get off at for the hospital?", "An welcher Haltestelle soll ich zum Krankenhaus absteigen?"));
        assertEquals("An welcher Station müssen wir aussteigen, um zur Burg zu kommen?",
                de("At which stop do we get off for the castle?", "An welcher Station müssen wir zur Burg absteigen?"));
        assertEquals("Können Sie uns sagen, wo wir aussteigen müssen, um zum Schloss zu kommen?",
                de("Could you tell us where to get off for the castle?", "Können Sie uns sagen, wo wir zum Schloss runterkommen?"));
        unchanged("Which stop should I get off at for the hospital?", "An welcher Haltestelle soll ich zum Bahnhof absteigen?");
        unchanged("Which stop should I get off at for the hospital?", "An welcher Haltestelle sollen wir zum Krankenhaus absteigen?");
        unchanged("Where should I get off my bike for the castle?", "Wo soll ich zum Schloss absteigen?");
    }

    @Test public void distinguishesSleepOnsetAndMaintenance() {
        assertEquals("Meine Schwester hat Schwierigkeiten, in Hotels einzuschlafen.",
                de("My sister has trouble falling asleep in hotels.", "Meine Schwester hat Schwierigkeiten, in Hotels zu schlafen."));
        assertEquals("Haben Sie Probleme, nach dem Trinken von Kaffee einzuschlafen?",
                de("Do you have trouble falling asleep after drinking coffee?",
                "Haben Sie Probleme, nach dem Trinken von Kaffee einschlafen zu können?"));
        String en = "I fall asleep easily but have trouble staying asleep.";
        String expected = "Ich schlafe leicht ein, habe aber Schwierigkeiten, durchzuschlafen.";
        assertEquals(expected, de(en, "Ich schlafe leicht ein, habe aber Schwierigkeiten zu schlafen."));
        unchanged(en, expected);
        unchanged(en, "Wir schlafen leicht ein, haben aber Schwierigkeiten zu schlafen.");
        assertEquals("Sie hat Probleme, durchzuschlafen.",
                de("She has difficulty staying asleep.", "Sie hat Probleme zu schlafen."));
    }

    @Test public void workHoursRequireOneMatchingRecurringWeekday() {
        String en = "What time do you get off work on Fridays?";
        assertEquals("Wann hast du freitags Feierabend?", de(en, "Wann kommst du am Freitag von der Arbeit?"));
        assertEquals("Wann hast du mittwochs Feierabend?",
                de("When do you finish work on Wednesdays?", "Wann hast du am Mittwoch Feierabend?"));
        unchanged(en, "Wann kommst du am Samstag von der Arbeit?");
        unchanged(en, "Wann hast du freitags Feierabend?");
        unchanged(en, "Wann hast du am Freitag oder am Dienstag Feierabend?");
        unchanged("When do you finish work on Friday?", "Wann hast du am Freitag Feierabend?");
    }
    @Test public void distinguishShiftsFromTheJourneyHome() {
        assertEquals("Um wie viel Uhr haben Sie dienstags Feierabend?",
                de("What time do you get off work on Tuesdays?", "Um wie viel Uhr kommen Sie am Dienstag von der Arbeit?"));
        unchanged("When do you get home from work on Tuesdays?", "Wann kommst du am Dienstag von der Arbeit?");
        unchanged("Do you have to be able to fall asleep?", "Haben Sie Probleme, einschlafen zu können?");
        unchanged("Can you fall asleep?", "Hast du Probleme, einschlafen zu können?");
        unchanged("Do you have trouble staying asleep?", "Haben Sie Probleme, durchschlafen zu können?");
    }
}
