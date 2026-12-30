package ru.fraza.translate;

import android.content.Context;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import ru.atlas.one.LocalUsers;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class Corrections496Test {
    private final Context c=RuntimeEnvironment.getApplication();

    @Test public void noModelNeededAndExactLanguageScriptAndCaseOnly()throws Exception{
        String text="a b",correct="свой вариант";
        assertTrue(Corrections496.set(c,"tlh-Piqd","ru",text,correct));
        assertNull(Corrections496.forPair(c,"tlh-Latn","ru").get(text));
        assertNull(Corrections496.forPair(c,"ru","tlh-Piqd").get(text));
        for(String wrong:new String[]{"a","A b"," a b","a b ","a b c","a  b"})
            assertNull(Corrections496.forPair(c,"tlh-Piqd","ru").get(wrong));
        Engine46.Plan p=Engine46.plan(c,Collections.singletonList(text),"tlh-Piqd","ru",Engine46.AUTO);
        assertTrue(p.send.isEmpty());
        assertFalse(p.remote());
        assertEquals("Мои исправления · офлайн",p.description());
        assertEquals(Collections.singletonList(correct),Engine46.run(c,p,false,k->{}));
        assertTrue(Corrections496.set(c,"tlh-Piqd","ru",text,"другой"));
        assertEquals("другой",Corrections496.forPair(c,"tlh-Piqd","ru").get(text));
        assertTrue(Corrections496.set(c,"tlh-Piqd","ru",text,null));
        assertTrue(Corrections496.forPair(c,"tlh-Piqd","ru").isEmpty());
    }
    @Test public void glossaryFirstMixedPlanSendsOnlyUnmatchedAndManualBypasses()throws Exception{
        assertTrue(Corrections496.set(c,"en","ru","hello","привет"));
        assertTrue(Corrections496.set(c,"en","ru","my phrase","моя фраза"));
        Engine46.Glossary glossary=new Engine46.Glossary(c,"en","ru");
        glossary.entries.put("hello","здравствуйте");glossary.store(c);
        List<String> raw=Arrays.asList("hello","my phrase");
        Engine46.Plan both=Engine46.plan(c,raw,"en","ru",Engine46.AUTO);
        assertEquals(Arrays.asList("здравствуйте","моя фраза"),Engine46.run(c,both,false,k->{}));
        assertTrue(both.description().contains("глоссарий")&&both.description().contains("исправления"));
        Engine46.Plan mixed=Engine46.plan(c,Arrays.asList("my phrase","thank you"),"en","ru",Engine46.AUTO);
        assertEquals(Collections.singletonList("thank you"),mixed.send);
        assertTrue(mixed.description().contains("исправления"));
        Engine46.Plan manual=Engine46.plan(c,raw,"en","ru",Offline47.ID);
        assertEquals(Collections.singletonList("my phrase"),manual.send);
        Engine46.Plan external=Engine46.plan(c,raw,"en","ru",Engine46.AUTO,false);
        assertEquals(Collections.singletonList("my phrase"),external.send);
    }
    @Test public void stalePlanAndProfileIsolation()throws Exception{
        assertTrue(Corrections496.set(c,"fr","ru","demain","завтра"));
        Engine46.Plan p=Engine46.plan(c,Collections.singletonList("demain"),"fr","ru",Engine46.AUTO);
        assertTrue(LocalUsers.select(c,LocalUsers.add(c,"Лиза")));
        assertTrue(Corrections496.forPair(c,"fr","ru").isEmpty());
        assertThrows(Engine46.Failure.class,()->Engine46.run(c,p,false,k->fail()));
    }
    @Test public void refuseOverflowAndInvalidEditsWithoutEviction(){
        for(int i=0;i<Corrections496.MAX;i++)
            assertTrue(Corrections496.set(c,"en","ru","key"+i,"значение"));
        assertFalse(Corrections496.set(c,"en","ru","excess","слово"));
        assertEquals("значение",Corrections496.forPair(c,"en","ru").get("key0"));
        assertTrue(Corrections496.set(c,"en","ru","key0","новое"));
        assertFalse(Corrections496.set(c,"en","ru","key1"," "));
        assertFalse(Corrections496.set(c,"en","ru","key0","\u0000"));
        assertEquals("новое",Corrections496.forPair(c,"en","ru").get("key0"));
    }
}
