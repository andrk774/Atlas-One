package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class Transit416Test {
    private static final String RU="rus_Cyrl", FR="fra_Latn", EN="eng_Latn";
    private static void check(String lang, String source, String raw, String expected) {
        assertEquals(expected, Transit416.fix(lang, EN, source, raw));
        assertEquals(expected, Transit416.fix(lang, EN, source, expected));
        assertEquals(raw, Transit416.fix(lang, "spa_Latn", source, raw));
    }
    @Test public void passengersGetOffAtAStop() {
        check(RU,"Давай сойдём на следующей остановке и пройдёмся вдоль реки.",
                "Let's go to the next stop and walk along the river.",
                "Let's get off at the next stop and walk along the river.");
        check(RU,"Нам нужно выйти на первой станции.",
                "We need to go to the first station.", "We need to get off at the first station.");
        check(RU,"Выйдите на этой остановке!", "Go to this stop!", "Get off at this stop!");
    }
    @Test public void noUnjustifiedAlighting() {
        String go = "Let's go to the next stop.";
        for (String s : new String[]{"Давай пойдём на следующую остановку.",
                "Давай не сойдём на следующей остановке.", "Давай выйдем на первой остановке.",
                "Давай сойдём на следующей станции.", "Давай сойдём на следующей остановке или раньше."})
            check(RU,s,go,go);
    }
    @Test public void publicTransportPassageRetainsTimeOfDay() {
        check(FR,"Le dernier bus du dimanche passe vers neuf heures du soir.",
                "Sunday's last bus leaves around nine o'clock.",
                "Sunday's last bus comes by around nine in the evening.");
        check(FR,"Le train passe à six heures du matin.",
                "The train departs at six.", "The train comes by at six in the morning.");
        check(FR,"Ce tramway passe vers une heure du matin.",
                "This streetcar passes around one.", "This streetcar comes by around one in the morning.");
    }
    @Test public void noGuessesAboutTheClockOrDirection() {
        String raw = "The bus leaves at six.";
        for(String s : new String[]{"Le bus passe vers six heures du soir.", "Le bus part à six heures du soir.",
                "Le train passe à six heures du matin.", "Le bus passe à sept heures du soir.",
                "Le bus passe à six heures.", "Le bus ne passe pas à six heures du soir."})
            check(FR,s,raw,raw);
        String already = "The bus comes by at six in the evening.";
        check(FR,"Le bus passe à six heures du soir.",already,already);
    }
}
