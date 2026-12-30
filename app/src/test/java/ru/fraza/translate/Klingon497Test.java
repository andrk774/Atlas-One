package ru.fraza.translate;
import org.junit.Test;
import static org.junit.Assert.*;

public class Klingon497Test {
    @Test public void scriptAndCapitalization(){
        assertEquals("\uf8db\uf8e5\uf8df\uf8db\uf8d4\uf8d6",Klingon497.toPiqd("nuqneH"));
        assertEquals("\uf8e0\uf8d0\uf8de\uf8d9\uf8d0\uf8e9!",Klingon497.toPiqd("Qapla'!"));
        assertEquals("qQngh ng tlh ch gh",Klingon497.toLatin(Klingon497.toPiqd("qQngh ng tlh ch gh")));
        assertEquals("12.",Klingon497.toLatin("\uf8f1\uf8f2\uf8fe"));
    }
    @Test public void preservesCodeAddressesAndNames(){
        String phrase="tlhIngan Hol 21 Android https://test.org/a \n\u0060code\u0060 test@site.com";
        String encoded=Klingon497.toPiqd(phrase);
        assertTrue(encoded.contains("Android https://test.org/a"));
        assertEquals(phrase,Klingon497.toLatin(encoded));
    }
    @Test(expected=Inference48.Unreliable.class) public void rejectUnconverted(){Klingon497.toLatin("Unconverted text");}
    @Test(expected=Inference48.Unreliable.class) public void rejectNonKlingon(){Klingon497.toPiqd("English words");}
}
