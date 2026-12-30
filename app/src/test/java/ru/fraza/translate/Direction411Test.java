package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.*;

public class Direction411Test {
    private static final String EN="eng_Latn", FR="fra_Latn", RU="rus_Cyrl";
    private static String apply(String to,String source,String out) {
        String result=Direction411.correct(EN,to,source,out);
        assertEquals(result,Direction411.correct(EN,to,source,result));
        return result;
    }

    @Test public void avoidInventingTheDirection() {
        assertEquals("Лифт сломан, так что нам придется идти по лестнице.",
                apply(RU,"The lift is broken, so we'll have to take the stairs.",
                        "Лифт сломан, так что нам придется подняться по лестнице."));
        assertEquals("Мне нужно идти по этой лестнице.",
                apply(RU,"I need to use these stairs.","Мне нужно спуститься по этой лестнице."));
        assertEquals("Можно идти по лестнице?",apply(RU,"Can we take the stairs?",
                "Можно подниматься по лестнице?"));
    }

    @Test public void preserveStatedDirectionAndOtherActions() {
        String raw="Нам придётся подняться по лестнице.";
        for(String src:new String[]{"We'll have to take the stairs up.","Take the stairs to the attic.",
                "Use the stairs to go down.","The stairs are broken.","Please don't take the stairs.",
                "Take the stairs and turn right.","\u0060Take the stairs\u0060","Take the stairs. Go up."})
            assertEquals(src,raw,apply(RU,src,raw));
        for(String out:new String[]{"Нельзя спускаться по лестнице.","Идите по лестнице.",
                "Нам нужно подняться по лестнице на чердак.","«Подняться по лестнице»",
                "Чтобы попасть на этаж, придётся подняться по лестнице."})
            assertEquals(out,apply(RU,"Take the stairs.",out));
    }

    @Test public void lowerLevelNotSpeed() {
        assertEquals("Pouvez-vous baisser un peu le volume de la musique ?",
                apply(FR,"Could you turn the music down a little?","Pouvez-vous ralentir la musique un peu ?"));
        assertEquals("Baissez légèrement le volume de la radio.",
                apply(FR,"Turn down the radio slightly.","Ralentissez légèrement la radio."));
        assertEquals("Baisse un peu le volume de la musique, s’il te plaît.",
                apply(FR,"Please turn your music down a bit.","Ralentis la musique, s’il te plaît."));
    }

    @Test public void preserveTempoAndContext() {
        String raw="Pouvez-vous ralentir la musique ?";
        for(String src:new String[]{"Can you slow the music down?","Turn down the tempo.",
                "Turn the radio down.","Could you turn the music up?","Please don't turn the music down.",
                "Turn the music down and turn on the radio.","He said “Turn the music down.”"})
            assertEquals(src,raw,apply(FR,src,raw));
        for(String out:new String[]{"Baissez la musique.","Ne ralentissez pas la musique.",
                "Ralentissez la radio.","Ralentir la musique de 10 %.","Ralentissez la musique et écoutez."})
            assertEquals(out,apply(FR,"Turn the music down.",out));
        assertEquals(raw,Direction411.correct("spa_Latn",FR,"Turn the music down.",raw));
        assertEquals(raw,apply(RU,"Turn the music down.",raw));
    }
}
