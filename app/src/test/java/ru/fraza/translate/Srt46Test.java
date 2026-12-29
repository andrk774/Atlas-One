package ru.fraza.translate;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class Srt46Test {
    static final String RAW="\ufeff007\r\n00:00:01,500 --> 00:00:02,700 X1:10\r\n<i>Hello</i>\r\nworld!\r\n\r\n12\r\n00:00:02,750 --> 00:00:05,000\r\n{\\an8}Bye!\r\n";
    static Srt46 read(String file)throws Exception{return Srt46.read(new ByteArrayInputStream(file.getBytes(StandardCharsets.UTF_8)));}
    static String save(Srt46 s,boolean dual)throws IOException{return new String(s.export(dual),StandardCharsets.UTF_8);}
    static BitSet marked(int... indexes){BitSet b=new BitSet();for(int i:indexes)b.set(i);return b;}
    @Test public void onlyPlainTextLeavesDeviceWithExactTagsAndTimes()throws Exception{
        Srt46 s=read(RAW);assertEquals(2,s.cues.size());
        Srt46.Selection first=s.select(marked(0));
        assertEquals(Arrays.asList("Hello","world!"),first.input);
        s.apply(first,Arrays.asList("Привет,","мир!"));
        assertEquals(RAW.replace("Hello","Привет,").replace("world!","мир!"),save(s,false));
        assertEquals(RAW.replace("world!","world!\r\n<i>Привет,</i>\r\nмир!"),save(s,true));
        assertEquals(RAW,s.source);assertEquals(1,s.finished());
        Srt46.Selection second=s.select(marked(1));assertEquals(Collections.singletonList("Bye!"),second.input);
        s.apply(second,Collections.singletonList("Пока!"));assertEquals(2,s.finished());
        assertTrue(save(s,false).contains("{\\an8}Пока!"));
    }
    @Test public void rejectMalformedAndStaleResultsAllOrNothing()throws Exception{
        Srt46 s=read(RAW);Srt46.Selection q=s.select(marked(0));Srt46 next=read(RAW);
        assertThrows(IOException.class,()->next.apply(q,Arrays.asList("Да","Нет")));
        assertThrows(IOException.class,()->s.apply(q,Collections.singletonList("только первая")));
        for(String malformed:new String[]{"\n00:00:00,000 --> 00:00:01,000","<b>другой тег</b>","",null,"-->"}){
            assertThrows(IOException.class,()->s.apply(q,Arrays.asList("первая",malformed)));
            assertEquals(0,s.finished());
        }
        assertThrows(IOException.class,()->s.export(false));
        s.apply(q,Arrays.asList("Раз","Два"));
        assertThrows(IOException.class,()->s.apply(q,Arrays.asList("Нет","Нет")));
        assertTrue(save(s,false).contains("Раз</i>"));
    }
    @Test public void strictUtf8AndTimeOrder(){
        for(String broken:new String[]{RAW.replace("02,700","01,000"),RAW.replace("01,500","61,500"),
                RAW.replace("\r\n\r\n12","\r\n12"),"not srt","0\n00:00:00,000 --> 00:00:02,000\n\n"}){
            assertThrows(IOException.class,()->read(broken));
        }
        assertThrows(IOException.class,()->Srt46.read(new ByteArrayInputStream(new byte[]{(byte)0xff})));
    }
    @Test public void boundedRequestsAndPartialFinalLine()throws Exception{
        Srt46 shortFile=read("1\n00:00:00,001 --> 00:00:03,000\nHi");
        shortFile.apply(shortFile.select(marked(0)),Collections.singletonList("Да"));
        assertTrue(save(shortFile,false).endsWith("\nДа"));
        StringBuilder many=new StringBuilder();
        for(int i=1;i<=101;i++)many.append(i).append("\n00:00:01,000 --> 00:00:02,000\nLine\n\n");
        Srt46 file=read(many.toString());BitSet set=new BitSet();set.set(0,101);
        assertThrows(IOException.class,()->file.select(set));
        set.clear(100);assertEquals(100,file.select(set).input.size());
    }
}
