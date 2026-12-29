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
