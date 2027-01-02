package ru.fraza.translate;

import java.io.IOException;
import org.junit.Test;
import static org.junit.Assert.*;

public class Retry413Test {
    @Test public void confirmsNewMotionVerbOnlyWithSameRequest() {
        String old="Let me know when the bus touches.";
        Retry413 p=Retry413.plan("Сообщи мне, когда автобус тронется с места.",old);
        assertNotNull(p);
        assertEquals("Сообщи мне, когда автобус начнёт движение.",p.normalized);
        String good="Let me know when the bus starts moving.";
        assertEquals(good,p.select(good,old));
        assertEquals(old,p.select("Let me know when the bus stops.",old));
        assertEquals(old,p.select("Let me know when the train starts moving.",old));
        assertEquals(old,p.select("I know when the bus starts moving.",old));
        assertNull(Retry413.plan("Сообщи мне, когда автобус тронется.",good));
        assertNull(Retry413.plan("Скажи, когда он коснётся окна.",old));
        assertNull(Retry413.plan("Скажи, когда поезд тронется.",old));
    }

    @Test public void keepsItemAndMissingSize() {
        String old="I wanted to try on a dress, but I wasn't my size.";
        Retry413 p=Retry413.plan("Я хотела примерить платье, но не было моего размера.",old);
        assertNotNull(p);
        assertEquals("Я хотела примерить платье, но у них не было моего размера.",p.normalized);
        String good="I wanted to try on the dress, but they didn't have my size.";
        assertEquals(good,p.select(good,old));
        assertEquals(good,p.select(good.replace("the dress","my dress"),old));
        assertEquals(old,p.select(good.replace("didn't have","had"),old));
        assertEquals(old,p.select(good.replace("dress","coat"),old));
        assertNull(Retry413.plan("Я хотела примерить своё платье, но не было моего размера.",old));
        assertNull(Retry413.plan("Я хотела примерить платье, но не было моего размера.",good));
    }

    @Test public void retryIsBoundedAndLocal() throws Exception {
        String s="Скажи, когда поезд тронется.";
        String first="Tell me when the train touches.";
        int[] calls={0};
        String r=Bilingual495.translate(s,Bilingual495.AUTO,(direct,text)->{
            assertTrue(direct);calls[0]++;
            if(calls[0]==1)return first;
            assertEquals("Скажи, когда поезд начнёт движение.",text);
            throw new IOException("no result");
        },new Bilingual495.Usage());
        assertEquals(2,calls[0]);assertEquals(first,r);
        calls[0]=0;
        Bilingual495.translate(s,Bilingual495.DIRECT,(direct,text)->{
            calls[0]++;return first;
        },new Bilingual495.Usage());
        assertEquals(1,calls[0]);
    }

    @Test(expected=InterruptedException.class) public void propagateUserCancellation() throws Exception {
        Bilingual495.translate("Скажи, когда поезд тронется.",Bilingual495.AUTO,(direct,text)->{
            if (text.contains("начнёт")) throw new InterruptedException();
            return "Tell me when the train touches.";
        },new Bilingual495.Usage());
    }
}
