package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.*;

public class Offline496Test {
    @Test public void caseDistinguishesUnitsAndSurvivesQuotes()throws Exception{
        Offline47.Pair p=new Offline47.Pair("pa-Arab","en");
        p.add("GB","gigabytes");p.add("Gb","gigabits");
        assertEquals("gigabits",p.translate("Gb").text);
        assertEquals("«gigabits!»",p.translate("«Gb!»").text);
        assertEquals("3 gigabytes, 4 gigabits",p.translate("3 GB, 4 Gb").text);
        assertFalse(p.preferred("GB",true));
        assertFalse(p.preferred("Gb",true));
    }
    @Test public void exactSurfaceWinsInEitherInsertionOrder()throws Exception{
        Offline47.Pair p=new Offline47.Pair("ce","en");
        p.add("ХӀинди","India");p.add("хӀинди","Hindi");
        assertEquals("Hindi",p.translate("хӀинди").text);
        assertEquals("India",p.translate("ХӀинди").text);
        Offline47.Pair q=new Offline47.Pair("ce","en");
        q.add("хӀинди","Hindi");q.add("ХӀинди","India");
        assertEquals("India",q.translate("ХӀинди").text);
        assertEquals("Hindi",q.translate("хӀинди").text);
    }
    @Test public void distinguishesDictionaryEntriesThatDifferOnlyInTerminalPunctuation()throws Exception{
        Offline47.Pair p=new Offline47.Pair("tlh-Latn","en");
        p.add("jIH.","I am");p.add("jIH","I");
        assertEquals("I",p.translate("jIH").text);
        assertEquals("I am.",p.translate("jIH.").text);
        assertEquals("«I am.»",p.translate("«jIH.»").text);
        assertEquals("«I am.»!",p.translate("«jIH.»!").text);
        assertEquals("«I».",p.translate("«jIH».").text);
        assertEquals("I am. «I am.» I, I am.",p.translate("jIH. «jIH.» jIH, jIH.").text);
        assertEquals("I.xyz",p.translate("jIH.xyz").text);
        assertFalse(p.contains("jih"));
    }
    @Test public void formatStringsAndCodeAreNeverTranslatedAsWords()throws Exception{
        Offline47.Pair p=new Offline47.Pair("en","ru");
        p.add("Hello","Привет");p.add("name","имя");p.add("s","с");p.add("Hello {name}","плохой ответ");
        String literals="{name} {user.name} %1$s %12$d %2$f `Hello name`";
        Offline47.Result r=p.translate("Hello "+literals+" name");
        assertEquals("Привет "+literals+" имя",r.text);
        assertEquals(2,r.matches);
        assertEquals(0,r.unknown);
        assertEquals("Привет {name}",p.translate("Hello {name}").text);
        assertEquals(0,p.translate(literals).matches);
        assertTrue(Offline47.LINK.matcher("`Hello name`").matches());
    }
    @Test public void exactApostropheOverridesNormalisedAlias()throws Exception{
        Offline47.Pair p=new Offline47.Pair("om","en");
        p.add("ji'a","moon");p.add("ji’a","month");
        assertEquals("month",p.translate("ji’a").text);
        assertEquals("moon",p.translate("ji'a").text);
        assertFalse(p.contains("."));
    }
    @Test public void scriptPunctuationAndNonbreakingSpacesSurviveAnExactHit()throws Exception{
        Offline47.Pair p=new Offline47.Pair("brx","en");
        p.add("खोला आफ्रिका","South Africa");
        String raw="\u00a0खोला आफ्रिका।\u00a0";
        assertTrue(p.contains(raw));
        assertEquals("\u00a0South Africa।\u00a0",p.translate(raw).text);
        Offline47.Pair q=new Offline47.Pair("ms-Arab","en");
        q.add("تريما کاسيه","thank you");
        assertTrue(q.translate("تريما کاسيه۔").exact);
        assertEquals("thank you۔",q.translate("تريما کاسيه۔").text);
    }
    @Test public void distinctAliasesDoNotBecomePreferredInAutoMode()throws Exception{
        Offline47.Pair p=new Offline47.Pair("ru","en");
        p.add("где","where is");p.add("где","where are");p.add("Где?","where");
        assertEquals("where?",p.translate("Где?").text);
        assertFalse(p.preferred("Где?",true));
        assertFalse(p.preferred("где",false));
        assertEquals("where is",p.translate("где").text);
        assertEquals("ATX460ZX https://example.org/где",p.translate("ATX460ZX https://example.org/где").text);
    }
}
