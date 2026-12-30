package ru.fraza.translate;

import java.util.ArrayList;
import java.util.List;
import java.io.IOException;
import static org.junit.Assert.*;
import org.junit.Test;

public final class Details411Test {
    private static final String SOURCE="My sister left her scarf on the sofa.";
    private static final String FIRST="Моя сестра оставила шарф.";
    private static final String SECOND="Моя сестра оставила свой шарф на диване.";
    @Test public void retrieveMissingObjectWithOtherDecoder()throws Exception{
        List<Boolean> calls=new ArrayList<>();
        String result=Bilingual495.translate(SOURCE,"auto",(direct,in)->{
            assertEquals(SOURCE,in);
            calls.add(direct); return direct?FIRST:SECOND;
        },new Bilingual495.Usage());
        assertEquals(SECOND,result);
        assertEquals(java.util.Arrays.asList(true,false),calls);
    }
    @Test public void keepFirstWhenCandidateDropsOrAddsSomething(){
        Details411 d=Details411.missing(SOURCE,FIRST);
        assertNotNull(d);
        for(String r:new String[]{"Моя сестра оставила шарф на кухне.","Моя сестра оставила на диване два шарфа.",
                "Моя сестра не оставила шарф на диване.","Сестра на диване.",
                "My sister left her scarf on the sofa.","Моя сестра оставила шарф на диване в пятницу."})
            assertFalse(r,d.prefer(SOURCE,FIRST,r));
    }
    @Test public void russianDirection(){
        String text="Бабушка забыла зонт в автобусе.",answer="Grandma forgot her umbrella.";
        Details411 d=Details411.missing(text,answer);
        assertNotNull(d);
        assertTrue(d.prefer(text,answer,"Grandma forgot her umbrella on the bus."));
        assertFalse(d.prefer(text,answer,"Grandma forgot her umbrella in a taxi."));
    }
    @Test public void noRetryWhenUnnecessaryOrRisky(){
        assertNull(Details411.missing(SOURCE,SECOND));
        assertNull(Details411.missing("My sister.","Она."));
        assertNull(Details411.missing("My sister lost 2 books.",FIRST));
        assertNull(Details411.missing("My sister didn't lose her scarf on the sofa.",FIRST));
        assertNull(Details411.missing("My sister lost a book at https://example.org",FIRST));
    }
    @Test public void retainValidPrimaryOnFailure()throws Exception{
        String out=Bilingual495.translate(SOURCE,"auto",(direct,in)->{
            if(!direct)throw new IOException();return FIRST;
        },new Bilingual495.Usage());
        assertEquals(FIRST,out);
    }
    @Test(expected=InterruptedException.class) public void interruptWhileChecking()throws Exception{
        Bilingual495.translate(SOURCE,"auto",(direct,in)->{
            if(!direct)throw new InterruptedException();return FIRST;
        },new Bilingual495.Usage());
    }
}
