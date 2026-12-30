package ru.fraza.translate;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public final class Bilingual495Test {
    @Test public void pairUsesDedicatedModelsOnlyForSupportedDirections(){
        assertEquals(10,Bilingual495.index("en","ru"));
        assertEquals(11,Bilingual495.index("ru","en"));
        for(String lang:new String[]{"fr","en-US","EN",null})
            assertEquals(-1,Bilingual495.index(lang,"ru"));
        assertEquals(-1,Bilingual495.index("ru","ru"));
    }
    @Test public void routeEachLineAndKeepBlankLinesIntact()throws Exception{
        Bilingual495.Usage usage=new Bilingual495.Usage();
        ArrayList<Boolean> routes=new ArrayList<>();
        String result=Bilingual495.translate("Hello\r\n \nID ۳\rhttps://atlas.one\nBye\n","auto",
                (direct,s)->{routes.add(direct);return direct?"О":"Н";},usage);
        assertEquals("О\r\n \nН\rН\nО\n",result);
        assertEquals(Arrays.asList(true,false,false,true),routes);
        assertEquals("OPUS-MT + NLLB · офлайн",usage.name("auto"));
    }
    @Test public void retriesLocallyAndReportsOnlyTheSuccessfulModel()throws Exception{
        Bilingual495.Usage usage=new Bilingual495.Usage();
        assertEquals("нажмите пробел",Bilingual495.translate("Hit the spacebar","auto",
                (direct,s)->direct?"космический бар":"нажмите пробел",usage));
        assertEquals("NLLB · офлайн",usage.name("auto"));
        assertEquals("OK",Bilingual495.translate("ID 42","auto",(direct,s)->{
            if(!direct)throw new Inference48.Unreliable();
            return "OK";
        },usage));
    }
    @Test public void clockRolloverAndNonTimeQuantities(){
        assertEquals("from 12:45 until 12:15",Bilingual495.numericClock("from a quarter to one until quarter past twelve"));
        assertEquals("Set an alarm for 7:45.",Bilingual495.numericClock("Set an alarm for a quarter to eight."));
        assertEquals("for a quarter to one",Bilingual495.numericClock("for a quarter to one"));
        assertEquals("At 11:45",Bilingual495.numericClock("At quarter to twelve"));
        assertEquals("It's 2:30.",Bilingual495.numericClock("It's half past two."));
        for(String s:new String[]{"Give a quarter to one of them.","from a quarter to one hundred",
                "https://atlas.one at half past two","«At half past two»","v4 at half past five"})
            assertEquals(s,Bilingual495.numericClock(s));
    }
    @Test public void serviceDomainOnlyAffectsAutomaticChoice()throws Exception{
        for(String s:new String[]{"Where is the ticket office?","I changed batteries.","The hotel is closed."}){
            assertEquals("N",Bilingual495.translate(s,"auto",(direct,t)->direct?"O":"N",new Bilingual495.Usage()));
            assertEquals("O",Bilingual495.translate(s,"opus",(direct,t)->direct?"O":"N",new Bilingual495.Usage()));
        }
    }
    @Test public void protectsNegatedStockAndFinancialActions()throws Exception{
        for(String s:new String[]{"We have not left yet.","It hasn’t arrived.","С карты списали оплату."})
            assertEquals("N",Bilingual495.translate(s,"auto",(direct,t)->direct?"O":"N",new Bilingual495.Usage()));
        String src="We haven't run out of fuel.";
        try{
            Bilingual495.translate(src,"opus",(direct,t)->"У нас больше нет топлива.",new Bilingual495.Usage());
            fail();
        }catch(Inference48.Unreliable expected){}
        assertEquals("Топливо не закончилось.",Bilingual495.translate(src,"auto",
                (direct,t)->"Топливо не закончилось.",new Bilingual495.Usage()));
    }
    @Test public void distinguishesParcelsOfLandFromMail()throws Exception{
        for(String s:new String[]{"A land parcel","Two parcels of agricultural land"})
            assertEquals("участок",Bilingual495.translate(s,"auto",(direct,t)->direct?"посылка":"участок",new Bilingual495.Usage()));
        assertEquals("посылка",Bilingual495.translate("She sent a parcel.","auto",
                (direct,t)->direct?"посылка":"участок",new Bilingual495.Usage()));
    }
    @Test public void explicitChoiceNeverSwitches()throws Exception{
        for(String mode:new String[]{"opus","nllb"}){
            ArrayList<Boolean> routes=new ArrayList<>();
            try{
                Bilingual495.translate("Hi",mode,(direct,s)->{routes.add(direct);return "";},new Bilingual495.Usage());
                fail();
            }catch(Inference48.Unreliable expected){assertEquals(Arrays.asList(mode.equals("opus")),routes);}
        }
    }
    @Test public void rejectionsStopAfterTwoCandidates()throws Exception{
        ArrayList<Boolean> routes=new ArrayList<>();
        try{
            Bilingual495.translate("Hi","auto",(direct,s)->{routes.add(direct);throw new Inference48.Unreliable();},new Bilingual495.Usage());
            fail();
        }catch(Inference48.Unreliable expected){assertEquals(Arrays.asList(true,false),routes);}
    }
    @Test public void interruptionAndReaderFailuresAreNeverRetried()throws Exception{
        ArrayList<Boolean> routes=new ArrayList<>();
        try{
            Bilingual495.translate("Hi","auto",(direct,s)->{routes.add(direct);throw new InterruptedException();},new Bilingual495.Usage());
            fail();
        }catch(InterruptedException expected){assertEquals(1,routes.size());}
        try{
            Bilingual495.translate("Hi","auto",(direct,s)->{routes.add(direct);throw new IOException();},new Bilingual495.Usage());
            fail();
        }catch(IOException expected){assertEquals(2,routes.size());}
    }
}
