package ru.fraza.translate;

import org.junit.Test;
import static org.junit.Assert.*;

public final class Inuktitut497Test {
    private static void pair(String roman,String syllabics){
        assertEquals(syllabics,Inuktitut497.toSyllabics(roman));
        assertEquals(roman,Inuktitut497.toLatin(syllabics));
    }
    @Test public void longVowelsAndFinals(){
        pair("inuktitut","ᐃᓄᒃᑎᑐᑦ");
        pair("nunavut","ᓄᓇᕗᑦ");
        pair("anaana ataata","ᐊᓈᓇ ᐊᑖᑕ");
        pair("ii uu aa","ᐄ ᐆ ᐋ");
        pair("p t k g m n l s j r v q ng nng ł h","ᑉ ᑦ ᒃ ᒡ ᒻ ᓐ ᓪ ᔅ ᔾ ᕐ ᕝ ᖅ ᖕ ᖖ ᖦ ᕻ");
    }
    @Test public void doubledConsonantsAreNotDoubledSyllables(){
        pair("aakka illu qimmiq","ᐋᒃᑲ ᐃᓪᓗ ᕿᒻᒥᖅ");
        pair("taqqiq","ᑕᖅᑭᖅ");
        assertEquals("taqqiq",Inuktitut497.toLatin("ᑕᖅᕿᖅ"));
        pair("nagga","ᓇᒡᒐ");
        pair("nngi nngii nngu nnguu nnga nngaa","ᙱ ᙲ ᙳ ᙴ ᙵ ᙶ");
        pair("ngi ngii ngu nguu nga ngaa","ᖏ ᖐ ᖑ ᖒ ᖓ ᖔ");
        assertEquals("nnga nnga nga",Inuktitut497.toLatin("ᓐᖓ ᖕᖓ ᖕᒐ"));
    }
    @Test public void dialectVariantsAndProtectedText(){
        assertEquals("ᐃᖃᓗᒃ",Inuktitut497.toSyllabics("Iqalok"));
        assertEquals("ai sai qai ngai",Inuktitut497.toLatin("ᐁ ᓭ ᙯ ᙰ"));
        pair("ai! 5 km B12 https://example.org/a `iu` {name}","ᐊᐃ! 5 km B12 https://example.org/a `iu` {name}");
        assertThrows(Inference48.Unreliable.class,()->Inuktitut497.toLatin("hello"));
        assertThrows(Inference48.Unreliable.class,()->Inuktitut497.toSyllabics("пример"));
    }
}
