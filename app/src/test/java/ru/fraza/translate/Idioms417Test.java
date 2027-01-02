package ru.fraza.translate;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class Idioms417Test {
    private static final String EN = "eng_Latn", DE = "deu_Latn", FR = "fra_Latn", ES = "spa_Latn";

    private static void check(String from, String to, String source, String translated, String expected) {
        String fixed = Idioms417.fix(from, to, source, translated);
        assertEquals(expected, fixed);
        assertEquals(fixed, Idioms417.fix(from, to, source, fixed));
    }

    private static void same(String from, String to, String source, String translated) {
        check(from, to, source, translated, translated);
    }

    @Test public void notification() {
        check(EN, DE, "Could you let me know when it arrives?",
                "Könntest du mich wissen lassen, wann es ankommt?",
                "Könntest du mir Bescheid sagen, wann es ankommt?");
        check(EN, DE, "Can you please let us know if it works?",
                "Können Sie uns bitte wissen lassen, ob es klappt?",
                "Können Sie uns bitte Bescheid sagen, ob es klappt?");
        same(EN, DE, "Can you let us know if it works?", "Kannst du mich wissen lassen, ob es klappt?");
        same(EN, DE, "Can you let me know the price?", "Kannst du mich den Preis wissen lassen?");
    }

    @Test public void collection() {
        check(FR, EN, "Tu pourrais passer acheter du lait en rentrant ?",
                "Could you come by and get some milk on the way home?",
                "Could you pick up some milk on the way home?");
        same(FR, EN, "Tu peux passer chez moi prendre du lait en rentrant ?",
                "Can you come by and get some milk on your way home?");
        same(FR, EN, "Tu peux passer prendre du lait ?", "Can you stop by and get milk on the way home?");
    }

    @Test public void callback() {
        check(EN, ES, "I’ll call you back as soon as I arrive.",
                "Te llamaré cuando llegue.", "Te devolveré la llamada en cuanto llegue.");
        same(EN, ES, "I'll call you as soon as I arrive.", "Te llamaré cuando llegue.");
        same(EN, ES, "I'll call you back when I arrive.", "Te llamaré cuando llegue.");
        same(EN, FR, "I'll call you back as soon as I arrive.", "Te llamaré cuando llegue.");
    }

    @Test public void scheduling() {
        check(ES, EN, "¿Te viene mejor por la tarde o por la noche?",
                "Do you feel better in the afternoon or in the evening?",
                "Would the afternoon or the evening work better for you?");
        same(ES, EN, "¿Te sientes mejor por la tarde?", "Do you feel better in the afternoon?");
        same(ES, EN, "¿Te viene mejor por la tarde?", "Does the afternoon suit you better?");
        same(ES, EN, "¿Te viene mejor por la tarde? ¿Qué tal?", "Do you feel better in the afternoon?");
    }
}
