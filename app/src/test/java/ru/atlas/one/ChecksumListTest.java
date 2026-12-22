package ru.atlas.one;
import java.util.*;
import java.io.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ChecksumListTest {
    String a="a".repeat(64),b="b".repeat(64);
    IOException fails(String text){
        return assertThrows(IOException.class,()->ChecksumList.read(new ByteArrayInputStream(text.getBytes("UTF-8"))));
    }
    @Test public void conflictingAliasesFailWithBothLines(){
        String error=fails("\uFEFF# test\n"+a+" *./путь с пробелом\n\n"+b+"  путь с пробелом").getMessage();
        assertTrue(error,error.contains("Строка 4")&&error.contains("строка 2")&&error.contains("Конфликт"));
    }
    @Test public void malformedDigestReportsAcceptedCount(){
        String error=fails("\uFEFF# test\r\n"+b+"  папка/мой файл\r\nZZZZ  broken").getMessage();
        assertTrue(error,error.contains("Строка 3")&&error.contains("принято 1"));
    }
    @Test public void portableRoundTrip()throws Exception{
        String name="папка/мой файл";
        byte[] rows=ChecksumList.export(Collections.singletonMap(name,"5 "+a));
        assertEquals(a+"  "+name+"\n",new String(rows,"UTF-8"));
        assertEquals(a,ChecksumList.read(new ByteArrayInputStream(rows)).get(name));
    }
}
