package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.*;

public final class Meitei497Test {
    private static void pair(String bengali,String mayek){
        assertEquals(mayek,Meitei497.toMeitei(bengali));
        assertEquals(bengali,Meitei497.toBengali(mayek));
    }
    @Test public void initialsCodasAndVowelCarriers(){
        pair("ইসিং ঙসি থা ভারত","ꯏꯁꯤꯡ ꯉꯁꯤ ꯊꯥ ꯚꯥꯔꯠ");
        pair("মসি ঐগী য়ুমনি।","ꯃꯁꯤ ꯑꯩꯒꯤ ꯌꯨꯝꯅꯤ꯫");
        pair("লাইরিক নত্তে।","ꯂꯥꯢꯔꯤꯛ ꯅꯠꯇꯦ꯫");
        pair("নহাক্কী মমিং করিনো?","ꯅꯍꯥꯛꯀꯤ ꯃꯃꯤꯡ ꯀꯔꯤꯅꯣ?");
        pair("স্কুল মফমদা","ꯁ꯭ꯀꯨꯜ ꯃꯐꯝꯗꯥ");
        assertEquals("ꯌꯨꯝ",Meitei497.toMeitei("য়ুম"));
    }
    @Test public void protectIdentifiersAndUrls(){
        pair("৫দা B12 3.5 + https://example.org/৫ `মমিং`","꯵ꯗꯥ B12 3.5 + https://example.org/৫ `মমিং`");
        pair("০১২৩৪৫৬৭৮৯","꯰꯱꯲꯳꯴꯵꯶꯷꯸꯹");
    }
    @Test public void noPretendConversionOfOtherScripts(){
        assertThrows(Inference48.Unreliable.class,()->Meitei497.toMeitei("mi khara"));
        assertThrows(Inference48.Unreliable.class,()->Meitei497.toBengali("মসি"));
        assertThrows(Inference48.Unreliable.class,()->Meitei497.toBengali("きょう"));
    }
}
