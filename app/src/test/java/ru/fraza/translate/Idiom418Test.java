package ru.fraza.translate;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class Idiom418Test {
    private static final String EN = "eng_Latn", ES = "spa_Latn", FR = "fra_Latn";

    private static void check(String from, String to, String source, String raw, String expected) {
        String fixed = Idiom418.fix(from, to, source, raw);
        assertEquals(expected, fixed);
        assertEquals(fixed, Idiom418.fix(from, to, source, fixed));
    }

    private static void same(String from, String to, String source, String raw) {
        check(from, to, source, raw, raw);
    }

    @Test public void portionsAndFruit() {
        check(EN, FR, "Can you save me a piece of the apple tart?",
                "Peux-tu m’épargner une tranche de la torte de pomme ?",
                "Peux-tu me garder une part de la tarte aux pommes ?");
        check(EN, FR, "Will you save us a slice of chocolate cake?",
                "Veux-tu nous épargner un morceau de gâteau au chocolat ?",
                "Veux-tu nous garder une part de gâteau au chocolat ?");
        check(EN, FR, "I love pear tart.", "J'aime la torte de poire.", "J'aime la tarte aux poires.");
        same(EN, FR, "Can you save me the trouble?", "Peux-tu m'épargner cette peine ?");
        same(EN, FR, "Can you save us a piece of cake?", "Peux-tu m'épargner un morceau de gâteau ?");
        same(EN, FR, "They ordered a pear cake.", "Ils ont commandé une torte de poire.");
    }

    @Test public void crowds() {
        check(EN, FR, "Let's reserve a table for two before it gets too busy.",
                "On va réserver une table pour deux avant qu’elle ne devienne trop occupée.",
                "On va réserver une table pour deux avant qu'il n'y ait trop de monde.");
        same(EN, FR, "Let's book a table before she gets too busy.",
                "On va réserver une table avant qu'elle ne soit trop occupée.");
    }

    @Test public void ordering() {
        check(EN, ES, "May I have the salad dressing on the side?",
                "¿Puedo tener el vendaje al lado?", "¿Puedo pedir el aderezo aparte?");
        check(EN, ES, "Can we get the dressing on the side, please?",
                "¿Podemos poner el vendaje al costado, por favor?", "¿Podemos pedir el aderezo aparte, por favor?");
        same(EN, ES, "Can we get the dressing on the side of his neck?", "¿Podemos poner el vendaje al costado?");
        same(EN, ES, "Can I get the dressing on the side?", "¿Podemos poner el vendaje al costado?");
        same(EN, ES, "Can we get the dressing on the side?", "¿Podemos pedir la vinagreta aparte?");
    }

    @Test public void dirtOnFootwear() {
        check(ES, EN, "Trajo los zapatos llenos de lodo.", "He brought the mud shoes.", "He brought the muddy shoes.");
        check(ES, EN, "Lava tus botas llenas de barro.", "Wash your mud boots.", "Wash your muddy boots.");
        same(ES, EN, "Lava tus botas para el barro.", "Wash your mud boots.");
        same(ES, EN, "Lava tus botas llenas de barro.", "Wash your mud shoes.");
        same(ES, EN, "Lava tus botas llenas de barro. Date prisa.", "Wash your mud boots. Hurry up.");
    }
}
