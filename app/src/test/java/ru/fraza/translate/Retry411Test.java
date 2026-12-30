package ru.fraza.translate;

import java.util.ArrayList;
import java.util.List;
import java.io.IOException;
import static org.junit.Assert.*;
import org.junit.Test;

public final class Retry411Test {
    private static final String INPUT="Около окна вьют гнездо две ласточки.";
    private static final String RAW="There are two clasps around the window.";
    private static final String FIX="Two swallows build a nest near the window.";
    @Test public void oneRetryDecodesReorderedSource()throws Exception{
        List<String> calls=new ArrayList<>();
        String out=Bilingual495.translate(INPUT,"auto",(direct,input)->{
            assertTrue(direct);
            calls.add(input);
            return calls.size()==1?RAW:FIX;
        },new Bilingual495.Usage());
        assertEquals(2,calls.size());
        assertEquals("Две ласточки строят гнездо около окна.",calls.get(1));
        assertEquals(FIX,out);
    }
    @Test public void wrongParticipantCountActionOrPlaceCannotWin(){
        Retry411 p=Retry411.plan(INPUT,RAW);
        assertNotNull(p);
        for(String candidate:new String[]{"A swallow builds a nest near the window.",
                "Two swallows are sleeping by the window.","Two swallows build a nest by the tree.",
                "Three swallows build a nest by the window.","Two birds build a nest by the window.",
                "Two swallows never build a nest by the window.","Two swallows build a nest by two windows."})
            assertFalse(candidate,p.accepts(candidate));
    }
    @Test public void aDifferentSubjectAndPredicate(){
        Retry411 p=Retry411.plan("На скамейке сидят три девочки.","They are waiting by the bench.");
        assertNotNull(p);
        assertEquals("Три девочки сидят на скамейке.",p.normalized);
        assertTrue(p.accepts("Three girls are sitting on a bench."));
        assertFalse(p.accepts("Three girls are sitting at the table."));
    }
    @Test public void skipCorrectNegatedQuotedOrUncounted(){
        assertNull(Retry411.plan(INPUT,FIX));
        for(String s:new String[]{"Около окна не вьют гнездо две ласточки.","Около окна вьют гнездо ласточки.",
                "«Около окна вьют гнездо две ласточки.»","Около окна сидят две Ласточки и собака.",
                "В городе стоят два автобуса.","Две ласточки строят гнездо около окна."})
            assertNull(s,Retry411.plan(s,RAW));
    }
    @Test public void optionalFailureCannotMaskTheUsableOriginal()throws Exception{
        assertEquals(RAW,Bilingual495.translate(INPUT,"auto",(direct,s)->{
            if(!INPUT.equals(s))throw new IOException();return RAW;
        },new Bilingual495.Usage()));
        assertEquals(RAW,Bilingual495.translate(INPUT,"auto",(direct,s)->INPUT.equals(s)?RAW:"Two girls are here.",new Bilingual495.Usage()));
    }
    @Test public void explicitEngineHasNoRetry()throws Exception{
        for(String engine:new String[]{"opus","nllb"}){
            List<String> calls=new ArrayList<>();
            String r=Bilingual495.translate(INPUT,engine,(direct,s)->{calls.add(s);return RAW;},new Bilingual495.Usage());
            assertEquals(1,calls.size()); assertEquals(RAW,r);
        }
    }
    @Test(expected=InterruptedException.class) public void cancellationPropagates()throws Exception{
        Bilingual495.translate(INPUT,"auto",(direct,s)->{if(!s.equals(INPUT))throw new InterruptedException();return RAW;},
                new Bilingual495.Usage());
    }
}
