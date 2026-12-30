package ru.fraza.translate;

import java.util.*;
import android.content.Context;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static ru.fraza.translate.Engine46.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class Quality491Test {
    @Test public void exactDictionaryHitRetainsSurroundingPunctuation()throws Exception{
        Offline47.Pair p=new Offline47.Pair("en","ru");
        p.add("water","вода");p.add("Where?","Где?");
        assertEquals("  «вода!»  ",p.translate("  «water!»  ").text);
        assertEquals("вода…",p.translate("water…").text);
        assertEquals("«Где?»",p.translate("«Where?»").text);
        assertEquals("Где?",p.translate("Where?").text);
        Offline47.Pair reverse=new Offline47.Pair("ru","en");
        reverse.add("салат «Цезарь»","Caesar salad");
        assertEquals("Caesar salad",reverse.translate("салат «Цезарь»").text);
        assertEquals("«Caesar salad»",reverse.translate("«салат «Цезарь»»").text);
    }
    @Test public void maskedTermAloneIsEnoughForLiteralMode()throws Exception{
        Context c=RuntimeEnvironment.getApplication();
        Glossary g=new Glossary(c,"en","ru");
        g.entries.put("Atlas","Атлас");
        Plan p=new Plan(c,"en","ru",Offline47.ID,Collections.singletonList("Atlas!"),g);
        assertEquals(Collections.singletonList("Атлас!"),Engine46.run(c,p,false,n->{}));
    }
    @Test public void markersWithoutGlossaryAreNeverInventedOrCountedAsTranslations()throws Exception{
        Glossary g=new Glossary(RuntimeEnvironment.getApplication(),"en","ru");
        assertThrows(Failure.class,()->g.restore("hello","привет ATX4699ZX"));
        assertEquals("ATX461ZX",g.restore("ATX461ZX","ATX461ZX"));
        assertThrows(Failure.class,()->g.restore("ATX461ZX","ATX462ZX"));
        Offline47.Pair p=new Offline47.Pair("en","ru");
        assertEquals(0,p.translate("ATX46").matches);
        assertEquals(0,p.translate("https://docs.test/ATX460ZX").matches);
    }
    @Test public void glossaryDoesNotSplitCombiningMarks()throws Exception{
        Glossary g=new Glossary(RuntimeEnvironment.getApplication(),"fr","ru");
        g.entries.put("cafe","кафе");
        assertEquals("cafe\u0301 ATX460ZX",g.mask("cafe\u0301 cafe"));
    }
    @Test public void percentagesAndPermilleArePartOfTheQuantity(){
        assertTrue(Inference48.distorted("Discount 12.5%","Скидка 12,5"));
        assertTrue(Inference48.distorted("Discount 5 %","Скидка 5‰"));
        assertFalse(Inference48.distorted("Discount 12.5%","Скидка 12,5\u00a0%"));
        assertFalse(Inference48.distorted("Discount 5%","خصم ٥٪"));
        assertFalse(Inference48.distorted("Discount 5%","İndirim %5"));
        assertFalse(Inference48.distorted("5% 10%","%5 %10"));
    }
    @Test public void unknownPlaceholderDoesNotLeakIntoUserText()throws Exception{
        Context c=RuntimeEnvironment.getApplication();
        Glossary g=new Glossary(c,"en","ru");
        g.entries.put("Book","Книга");
        String input=g.mask("Book available.");
        assertThrows(Failure.class,()->g.restore(input,input+" ATX4699ZX"));
        assertEquals("Книга available.",g.restore(input,input));
    }
    @Test public void protectedUrlsAreNotGlossaryTerms()throws Exception{
        Glossary g=new Glossary(RuntimeEnvironment.getApplication(),"en","ru");
        g.entries.put("Atlas","Атлас");
        String input="Atlas https://docs.test/Atlas Atlas@docs.test";
        assertEquals("ATX460ZX https://docs.test/Atlas Atlas@docs.test",g.mask(input));
    }
    @Test public void rejectAlteredQuantitiesAndRepeatedPhrases(){
        assertTrue(Inference48.unreliable("Buy 125 tickets","Купить 12 билетов"));
        assertTrue(Inference48.unreliable("My flight 723","Мой рейс"));
        assertTrue(Inference48.unreliable("Good evening.","добрый вечер добрый вечер добрый вечер"));
        assertFalse(Inference48.unreliable("Flight 123","رحلة ١٢٣"));
    }
    @Test public void unsupportedApostropheInsideWordHasSafeFallback()throws Exception{
        try(java.io.InputStream input=RuntimeEnvironment.getApplication().getAssets().open("neural48/tokenizer48.bin")){
            Tokenizer48 t=new Tokenizer48(input);
            for(String word:Arrays.asList("mustn’t","laak’i")){
                assertTrue(Arrays.stream(t.encode(word)).anyMatch(id->id==3));
                assertArrayEquals(t.encode(word.replace('’','\'')),Inference48.nllbPieces(t,word));
            }
            assertArrayEquals(t.encode("‘book’"),Inference48.nllbPieces(t,"‘book’"));
            assertArrayEquals(t.encode("𑂥𑂳𑂪𑂪"),Inference48.nllbPieces(t,"𑂥𑂳𑂪𑂪"));
        }
    }
    @Test public void clocksDecimalsAndSign(){
        assertEquals("Arrive at 21:05.",Inference48.preserveTime("В 21:05.","Arrive at 9:05."));
        assertEquals("9:15",Inference48.preserveTime("В 21:05.","9:15"));
        assertEquals("9:05 AM",Inference48.preserveTime("В 21:05.","9:05 AM"));
        assertEquals("9:05",Inference48.preserveTime("21:05, 21:05","9:05"));
        assertTrue(Inference48.distorted("Баланс −12,50","Balance 12.50"));
        assertFalse(Inference48.distorted("Баланс −12,50","Balance -12.50"));
        assertTrue(Inference48.distorted("Рейс 12:10","Flight 10:12"));
        assertFalse(Inference48.distorted("Дни 3 и 4","Days 4 and 3"));
    }
    @Test public void rawUrlsArePreservedInLiteralMode()throws Exception{
        Offline47.Pair p=new Offline47.Pair("en","ru");
        p.add("book","книга");
        assertEquals("книга HTTPS://example.org/book",p.translate("book HTTPS://example.org/book").text);
    }
}
