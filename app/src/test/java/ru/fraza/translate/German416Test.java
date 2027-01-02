package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class German416Test {
    private static final String EN = "eng_Latn", DE = "deu_Latn";

    private static void check(String from, String src, String raw, String expected) {
        String to = EN.equals(from) ? DE : EN;
        String fixed = German416.fix(from, to, src, raw);
        assertEquals(src, expected, fixed);
        assertEquals(src, fixed, German416.fix(from, to, src, fixed));
        assertEquals(raw, German416.fix(from, "rus_Cyrl", src, raw));
    }

    @Test public void retainEarlierDirection() {
        check(EN, "Can we move our appointment up by half an hour?",
                "Können wir unseren Termin um eine halbe Stunde verschieben?",
                "Können wir unseren Termin um eine halbe Stunde vorverlegen?");
        check(EN, "Could you move up the meeting by 15 minutes?",
                "Könntest du die Besprechung um 15 Minuten verschieben?",
                "Könntest du die Besprechung um 15 Minuten vorverlegen?");
        check(EN, "Let's move this session up two days.",
                "Lass uns die Sitzung um zwei Tage verschieben.",
                "Lass uns die Sitzung um zwei Tage vorverlegen.");
    }

    @Test public void keepOtherDirections() {
        String raw = "Können wir das Treffen um eine Stunde verschieben?";
        for (String src : new String[]{"Can we move the meeting back an hour?",
                "Can we move the meeting by an hour?", "Can we move the meeting up to an hour?",
                "Can we move the meeting up an hour or postpone it?", "Can we move the table up an hour?"})
            check(EN, src, raw, raw);
        String src = "Can we move the meeting up an hour?";
        String early = "Können wir das Treffen um eine Stunde nach vorne verschieben?";
        check(EN, src, early, early);
    }

    @Test public void keepMetricWeights() {
        check(DE, "Bringst du mir vom Markt ein halbes Kilo Kirschen mit?",
                "Can you bring me a pound of cherries from the market?",
                "Can you bring me half a kilo of cherries from the market?");
        check(DE, "Ein halbes Kilogramm Reis reicht.", "One pound of rice is enough.",
                "Half a kilo of rice is enough.");
        check(DE, "Mit einem halben Kilo Mehl backe ich Brot.", "I bake bread with a pound of flour.",
                "I bake bread with half a kilo of flour.");
    }

    @Test public void guardAmbiguousMass() {
        String raw = "I need a pound of rice.";
        for (String src : new String[]{"Ich brauche ein Pfund Reis.", "Ich brauche ein Kilo Reis.",
                "Ich brauche ein halbes Kilo Reis und ein Pfund Mehl.", "Ein halbes Kilo Reis und 500g Mehl."})
            check(DE, src, raw, raw);
        String src = "Ich brauche ein halbes Kilo Reis.";
        for (String text : new String[]{"I need half a pound of rice.", "I need a pound of rice and a pound of flour.",
                "I need half a kilo of rice.", "I need a pound."})
            check(DE, src, text, text);
    }

    @Test public void leaveMoverUnspecified() {
        String raw = "I've been sleeping much better since we moved.";
        check(DE, "Seit dem Umzug schlafe ich viel besser als früher.", raw,
                "I've been sleeping much better since the move.");
        check(DE, "Ich lese seit dem Umzug mehr.", "Since we moved, I read more.",
                "Since the move, I read more.");
        for (String src : new String[]{"Seit unserem Umzug schlafe ich besser.",
                "Seit dem Umzug schlafen wir besser.", "Seit dem Umzug wohne ich mit unserem Sohn zusammen."})
            check(DE, src, raw, raw);
        check(DE, "Seit dem Umzug kaufe ich ein halbes Kilo Reis pro Woche.",
                "I buy a pound of rice a week since we moved.",
                "I buy half a kilo of rice a week since the move.");
        String text = "I read more since we moved in.";
        check(DE, "Seit dem Umzug lese ich mehr.", text, text);
    }
}
