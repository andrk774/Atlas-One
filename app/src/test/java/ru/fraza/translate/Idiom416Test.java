package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Idiom416Test {
    private static final String EN = "eng_Latn", DE = "deu_Latn", FR = "fra_Latn";

    private static void check(String src, String text, String raw, String expected) {
        String dst = EN.equals(src) ? DE : EN;
        String fixed = Idiom416.fix(src, dst, text, raw);
        assertEquals(text, expected, fixed);
        assertEquals(text, fixed, Idiom416.fix(src, dst, text, fixed));
        assertEquals(raw, Idiom416.fix(src, "spa_Latn", text, raw));
    }

    @Test public void flexibleClothes() {
        check(EN, "Will my boots stretch with wear?", "Werden sich meine Stiefel beim Tragen erstrecken?",
                "Werden sich meine Stiefel beim Tragen weiten?");
        check(EN, "These gloves might stretch.", "Diese Handschuhe könnten sich erstrecken.",
                "Diese Handschuhe könnten sich weiten.");
        String raw = "Die Schuhe werden sich erstrecken.";
        check(EN, "The shoes stretch across the room.", raw, raw);
        check(EN, "The shelves stretch along the wall.", raw, raw);
    }

    @Test public void tomorrowMorning() {
        check(DE, "Wir kommen erst morgen früh an.", "We won't arrive until morning.",
                "We won't arrive until tomorrow morning.");
        String raw = "I'm delayed, and I won't be back till morning.";
        check(DE, "Ich habe Verspätung und komme erst morgen früh.", raw,
                "I'm delayed, and I won't arrive until tomorrow morning.");
        check(DE, "Ich komme erst morgen früh zurück.", raw, raw);
        check(DE, "Ich komme erst am Montagmorgen.", raw, raw);
    }

    @Test public void locationForProposals() {
        check(FR, "On se rejoint devant la gare demain ?", "I'll meet you at the station tomorrow?",
                "Shall we meet in front of the station tomorrow?");
        check(FR, "On se retrouve devant le cinéma avant midi ?", "We meet at the movies before noon?",
                "Shall we meet in front of the movie theater before noon?");
        String raw = "Can we meet at the museum?";
        check(FR, "On se retrouve au musée ?", raw, raw);
        check(FR, "On se retrouve devant la gare ?", raw, raw);
        check(FR, "On se retrouve devant le musée d'art ?", raw, raw);
    }

    @Test public void droppedConcession() {
        check(FR, "J'ai beau essayer, je ne comprends pas.", "I can't understand.",
                "No matter how hard I try, I can't understand.");
        check(FR, "Nous avons beau essayer, nous n’y arrivons pas.", "We still cannot do it.",
                "No matter how hard we try, we still cannot do it.");
        String raw = "I cannot do it.";
        check(FR, "Je n'y arrive pas.", raw, raw);
        check(FR, "Tu as beau essayer, je n'y arrive pas.", raw, raw);
        check(FR, "J’ai beau essayer de dormir, je n’y arrive pas.", raw, raw);
    }
}
