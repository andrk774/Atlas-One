package ru.fraza.translate;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.regex.Matcher;
import org.junit.Test;
import static org.junit.Assert.*;
import static ru.fraza.translate.Inference48.*;

public final class Inference493Test {
    @Test public void literalsKeepUnicodeMailAndDoNotEatFollowingSentences(){
        String url="https://example.org/a?ref=10&mode=full";
        String mail="jo.o'neil+help@example.org";
        String unicode="почта+архив@пример.рф";
        String input="«"+url+"»。次です。\r\n"+mail+" "+unicode+"\u2028ATX460ZX\t😃";
        ArrayList<String> found=new ArrayList<>();
        Matcher m=LITERAL.matcher(input);
        while(m.find())found.add(m.group());
        assertEquals(Arrays.asList("«",url,"»","\r\n",mail,unicode,"\u2028","ATX460ZX","\t","😃"),found);
        assertFalse(LITERAL.matcher("25 °C").find());
    }
    @Test public void keepsVersionPrefixes(){
        assertTrue(distorted("Установите v2.0.1.","Install 2.0.1."));
        assertFalse(distorted("Установите v2.0.1.","Install v2.0.1."));
    }
    @Test public void keepsCodeLettersWhenTheModelTransliteratesThem(){
        assertEquals("Автобус 42A с B12.",preserveCodes("From B12 take 42A.","Автобус 42А с Б12."));
        assertEquals("A12, B12",preserveCodes("B12, A12","A12, B12"));
        assertThrows(Unreliable.class,()->preserveCodes("Gate B12","Выход 12"));
        assertThrows(Unreliable.class,()->preserveCodes("A12, B12","А12, Б12"));
    }
    @Test public void restoreOnlyUnambiguousTemperatureScale(){
        assertEquals("25 °C outside.",preserveScale("На улице 25 °C.","25 degrees outside."));
        assertEquals("25 °F.",preserveScale("It is 25 °F.","25 градусов."));
        assertEquals("25 degrees Celsius.",preserveScale("25 °C","25 degrees Celsius."));
        assertEquals("25 ° C.",preserveScale("25 °C","25 ° C."));
        assertEquals("20 degrees.",preserveScale("25 °C","20 degrees."));
        assertEquals("20 degrees.",preserveScale("20 °C, 30 °F","20 degrees."));
    }
    @Test public void periodIsRemovedOnlyBeforeContinuation(){
        assertEquals("См.",punctuation("See","См.",false));
        assertEquals("Смотри",punctuation("See","Смотри .",true));
        assertEquals("Куда?",punctuation("Where?","Куда.",false));
        assertEquals("كيف؟",punctuation("How?","كيف؟",false));
    }
    @Test public void largeChunksPreferClausesAndKeepNumbersAndGraphemesIntact(){
        String left=String.join("",Collections.nCopies(75,"word "));
        int cut=splitPoint(left+"clause, "+left);
        assertEquals(left.length()+"clause, ".length(),cut);
        for(String item:Arrays.asList("123.45 kg","AB-10022","12:34:56","\u0060do not split this\u0060")){
            int n=splitPoint(left+item+" "+left);
            assertTrue(item,n<=left.length()||n>=left.length()+item.length());
        }
        String letters=String.join("",Collections.nCopies(301,"e\u0301"));
        assertEquals(0,splitPoint(letters)%2);
    }
    @Test public void rejectsPunctuationAndDigitsInsteadOfWords(){
        assertTrue(distorted("Take two tablets.","..."));
        assertTrue(distorted("Take 2 tablets.","2"));
        assertFalse(distorted("Take 2 tablets.","Примите 2 таблетки."));
    }
    @Test public void quantitiesRetainSignsAndRecognizedUnits(){
        assertTrue(distorted("Temperature −\u00a012 °C","Температура 12 °С"));
        assertTrue(distorted("Phone +41","Телефон 41"));
        assertTrue(distorted("Give 500 mg","Дайте 500 г"));
        assertTrue(distorted("Read 25 MB","Прочитайте 25 ГБ"));
        assertTrue(distorted("Water at 25 °C","Вода при 25 °F"));
        assertFalse(distorted("Water at − 25 °C","Вода при -25 °С"));
        assertFalse(distorted("Read 25 MB","Прочитайте 25\u202fМБ"));
        assertFalse(distorted("Give 1.5 kg","Дайте 1,5 килограмма"));
        assertFalse(distorted("Take 3 g and 5 mg","Возьмите 5 мг и 3 г"));
        assertTrue(distorted("Take 3 g and 5 mg","Возьмите 5 г и 3 мг"));
    }
    @Test public void inlineCodeMustSurviveIntact(){
        assertFalse(distorted("Set \u0060max_size=2\u0060","Укажите \u0060max_size=2\u0060"));
        assertTrue(distorted("Set \u0060max_size=2\u0060","Укажите \u0060min_size=2\u0060"));
    }
}
