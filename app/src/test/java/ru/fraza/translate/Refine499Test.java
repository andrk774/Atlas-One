package ru.fraza.translate;

import static org.junit.Assert.*;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class Refine499Test {
    private static final String SOURCE="Farmers are growing vegetables.";
    @Test public void gateSkipsQuestionsNamesManualSettingsAndProtectedData(){
        for(String tag:new String[]{"+abk","+b:cos","+b:yua","dik_Latn","nus_Latn","ibo_Latn","shn_Mymr"}){
            assertTrue(tag,Refine499.enabled(tag,SOURCE,"auto"));
            for(String s:new String[]{"Are farmers growing vegetables?","Farmers grow 12 vegetables.",
                    "Farmers are not growing vegetables.","John called Maria yesterday.","See https://host.dev",
                    "Write "+(char)96+"city"+(char)96+" here.","People read. Others sleep.","Good morning.",
                    "I want a train ticket.","Turn left before school.","Farmers grow vegetables\n"})
                assertFalse(s,Refine499.enabled(tag,s,"auto"));
            for(String mode:new String[]{"beam","fast",null})assertFalse(Refine499.enabled(tag,SOURCE,mode));
        }
        for(String s:new String[]{"+p:bcl","~bts","+i:brx","eng_Latn","+b:ach","rus_Cyrl"})
            assertFalse(Refine499.enabled(s,SOURCE,"auto"));
    }
    @Test public void betterReverseEvidenceCanSelectOnlyAForwardAnswer()throws Exception{
        List<String> attempts=new ArrayList<>();
        String answer=Refine499.select(SOURCE,true,(s,alt)->{
            attempts.add(s);return alt?"cultivo":"animal";
        },(s,unused)->"animal".equals(s)?"People feed animals.":"Farmers grow vegetables.");
        assertEquals("cultivo",answer);
        assertEquals(List.of(SOURCE,SOURCE),attempts);
    }
    @Test public void orderPolarityAndReplacementOfSpeakerAreGuarded()throws Exception{
        assertTrue(Refine499.score("Dogs chase cats.","Cats chase dogs.")<.65);
        assertEquals(0,Refine499.score(SOURCE,"Farmers never grow vegetables."),0);
        for(String bad:new String[]{"Farmers do not grow vegetables.","I saw farmers growing vegetables.",
                "Farmers grow vegetables 22.","Farmers are growing vegetables."}){
            String output=Refine499.select(SOURCE,true,(s,g)->g?(bad.contains("22")?"otra 22":bad.equals(SOURCE)?SOURCE:"otra"):"primer",
                    (s,g)->s.equals("primer")?"People are working.":bad);
            assertEquals(bad,"primer",output);
        }
    }
    @Test public void noExtraDecodeIfMatchedAndNoFailureOnSecondaryRejection()throws Exception{
        String out=Refine499.select(SOURCE,false,(s,g)->{
            assertEquals(SOURCE,s);return "primer";
        },(s,g)->SOURCE);
        assertEquals("primer",out);
        assertEquals("primer",Refine499.select(SOURCE,true,(s,g)->"primer",
                (s,g)->{throw new Inference48.Unreliable();}));
        assertEquals("primer",Refine499.select(SOURCE,true,(s,g)->{
            if(g)throw new UnsupportedOperationException();
            return "primer";
        },(s,g)->"The city sleeps."));
    }
    @Test(expected=InterruptedException.class) public void cancellationPropagates()throws Exception{
        Refine499.select(SOURCE,false,(s,g)->"primer",(s,g)->{throw new InterruptedException();});
    }
    @Test public void terminalStopFollowsTheOriginal()throws Exception{
        assertEquals("cosecha.",Refine499.select(SOURCE,false,
                (s,g)->s.endsWith(".")?"lluvia":"cosecha",(s,g)->"lluvia".equals(s)?"Rain.":SOURCE));
    }
    @Test public void fakauaDoesNotChangeQuotesOrCode(){
        String plain="ʻOku lelei ʻa e ʻaho.";
        assertEquals(plain,Refine499.tongan("‘ Oku lelei ‘ a e ‘ aho."));
        for(String text:new String[]{plain,"‘ Apple ‘ orange ’","‘ Apple", "https://example.org ‘ a ‘ e"})
            assertEquals(text,Refine499.tongan(text));
        assertEquals("Fine.",Refine499.english(plain,"‘ Fine."));
        assertEquals("‘ Fine ’",Refine499.english(plain,"‘ Fine ’"));
    }
    private static String sent(String input,String mode)throws Exception{
        return Bilingual495.translate(input,mode,(direct,s)->s,new Bilingual495.Usage());
    }
    @Test public void ordinaryMeaningsArePreservedOutsideTheirContext()throws Exception{
        assertEquals("Батарея моего планшета разрядилась.",sent("У меня сел планшет.",Bilingual495.AUTO));
        assertEquals("Аптека работает днём и ночью.",sent("Аптека работает круглосуточно.",Bilingual495.AUTO));
        for(String s:new String[]{"Он сел на скамейку.","У меня сел голос.","Снять наличные деньги.",
                "Магазин не работает круглосуточно.","My car is running low on fuel.","Please check in the bag."})
            assertEquals(s,s,sent(s,Bilingual495.AUTO));
        for(String manual:new String[]{"nllb","opus"})
            assertEquals("The battery was running low.",sent("The battery was running low.",manual));
    }
}
