package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static ru.fraza.translate.Meaning494.clarify;

public final class Context494Test {
    private static final String EN="eng_Latn", RU="rus_Cyrl";
    @Test public void wireAndLanguageStayDistinct(){
        assertEquals("A bank transfer",clarify(RU,EN,"Банковский перевод","A bank translation"));
        assertEquals("The translation",clarify(RU,EN,"В банке взяли комиссию за перевод текста","The translation"));
        assertEquals("A translation",clarify(RU,EN,"Перевод с испанского","A translation"));
    }
    @Test public void naturalWaterIsNotAFountain(){
        assertEquals("A spring in the forest",clarify(RU,EN,"Родник в лесу","A fountain in the forest"));
        assertEquals("Spring and fountain",clarify(RU,EN,"Родник и фонтан","Spring and fountain"));
    }
    @Test public void keyboardNotWhitespace(){
        assertEquals("Hold the space bar",clarify(RU,EN,"Удерживайте пробел","Hold the blank"));
        assertEquals("Press the space bar",clarify(RU,EN,"Нажмите пробел","Press the space bar"));
        assertEquals("Close the gap",clarify(RU,EN,"Устраните пробел","Close the gap"));
        assertEquals("Нажми пробел",clarify(EN,RU,"Hit the spacebar","Нажми на полосу"));
        assertEquals("Нажми на полосу",clarify(EN,RU,"Tap the strip","Нажми на полосу"));
    }
    @Test public void domesticProductsAndAshes(){
        assertEquals("Стиральным порошком",clarify(EN,RU,"Laundry detergent","Прахом"));
        assertEquals("Прах",clarify(EN,RU,"Ashes and washing powder","Прах"));
        assertEquals("Прах",clarify(EN,RU,"Dust","Прах"));
    }
    @Test public void volumeDoesNotMeanMute(){
        assertEquals("Немного убавьте громкость",clarify(EN,RU,"Lower the volume a bit","Выключите звук"));
        assertEquals("Выключите звук",clarify(EN,RU,"Turn down the volume to zero","Выключите звук"));
    }
    @Test public void directionOnlyInRoadContext(){
        assertEquals("Держитесь левее на развилке",clarify(EN,RU,"Stay left at a fork","Держитесь прямо у вилки"));
        assertEquals("Стойте у вилки",clarify(EN,RU,"Stand by the fork","Стойте у вилки"));
        assertEquals("At the fork",clarify(RU,EN,"У развилки","On the turn"));
        assertEquals("At the turn",clarify(RU,EN,"На повороте","At the turn"));
    }
}
