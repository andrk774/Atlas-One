package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Weather414Test {
    private static void check(String from, String to, String src, String out, String expected) {
        assertEquals(src, expected, Weather414.fix(from, to, src, out));
        assertEquals(src, expected, Weather414.fix(from, to, src, expected));
        assertEquals(out, Weather414.fix(to, from, src, out));
    }

    @Test public void windInflection() {
        check("eng_Latn", "rus_Cyrl", "The wind usually dies down after sunset.",
                "Обычно ветер умирает после захода солнца.", "Обычно ветер стихает после захода солнца.");
        check("eng_Latn", "rus_Cyrl", "By noon the wind died down.", "К полудню ветер умер.", "К полудню ветер стих.");
        check("eng_Latn", "rus_Cyrl", "Will the wind die down?", "Ветер умрёт?", "Ветер стихнет?");
        check("eng_Latn", "rus_Cyrl", "The winds are dying down.", "Ветры умирают.", "Ветры стихают.");
        check("eng_Latn", "rus_Cyrl", "The wind should die down.", "Ветер должен умереть.", "Ветер должен стихнуть.");
    }

    @Test public void preserveUnrelatedVerbs() {
        check("eng_Latn", "rus_Cyrl", "The wind dies.", "Ветер умирает.", "Ветер умирает.");
        check("eng_Latn", "rus_Cyrl", "The wind dies down.", "Ветер ослабевает.", "Ветер ослабевает.");
        check("eng_Latn", "rus_Cyrl", "The wind dies down as he dies.", "Ветер стихает, когда он умирает.",
                "Ветер стихает, когда он умирает.");
        check("eng_Latn", "rus_Cyrl", "The wind died down and he died from the wind.",
                "Ветер стих, и от ветра умер он.", "Ветер стих, и от ветра умер он.");
        check("eng_Latn", "rus_Cyrl", "The noise died down.", "Ветер умер.", "Ветер умер.");
    }

    @Test public void sunProtection() {
        check("spa_Latn", "eng_Latn", "¿Cuánto cuesta alquilar una sombrilla para todo el día?",
                "How much does it cost to rent an umbrella for an entire day?",
                "How much does it cost to rent a sun umbrella for an entire day?");
        check("spa_Latn", "eng_Latn", "Alquilamos dos sombrillas.", "We rented two umbrellas.", "We rented two sun umbrellas.");
        check("spa_Latn", "eng_Latn", "La sombrilla está en la playa.", "The umbrella is on the beach.",
                "The sun umbrella is on the beach.");
    }

    @Test public void preserveOtherUmbrellas() {
        keep("¿Puedo alquilar un paraguas?", "Can I rent an umbrella?");
        keep("Alquilo una sombrilla y un paraguas.", "I rent an umbrella and an umbrella.");
        keep("Alquilamos una sombrilla para la lluvia.", "We rent an umbrella for the rain.");
        keep("Alquilo una sombrilla.", "I rent a beach umbrella.");
        keep("Alquilo una sombrilla.", "I rent a parasol.");
        keep("Alquilo una sombrilla.", "I rent umbrellas.");
        keep("Alquilo una sombrilla.", "I rent an umbrella and an umbrella.");
        keep("Alquilo una «sombrilla».", "I rent an umbrella.");
    }

    private static void keep(String src, String out) {
        check("spa_Latn", "eng_Latn", src, out, out);
    }
}
