package ru.reader;

import java.nio.charset.Charset;
import java.time.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class Reading34Test {
    @Test public void utf8PreviewAcceptsSplitCharactersAndLiteralReplacement()throws Exception{
        for(String tail:new String[]{"я","€","🌒"}){
            byte[] book=("a".repeat(2047)+tail).getBytes("UTF-8");
            assertTrue(ReadingTools.utf8Preview(Arrays.copyOf(book,2048)));
        }
        assertTrue(ReadingTools.utf8Preview("\uFFFD".getBytes("UTF-8")));
        assertFalse(ReadingTools.utf8Preview("Я".getBytes("windows-1251")));
        assertFalse(ReadingTools.utf8Preview("Кириллица".getBytes("windows-1251")));
    }
    @Test public void midnightDividesOnlyForegroundDuration(){
        long end=Instant.parse("2026-02-02T00:02:00Z").toEpochMilli();
        Map<LocalDate,Long> days=ReadingTools.split(end,300000,ZoneOffset.UTC);
        assertEquals(2,days.size());
        assertEquals(Long.valueOf(180000),days.get(LocalDate.parse("2026-02-01")));
        assertEquals(Long.valueOf(120000),days.get(LocalDate.parse("2026-02-02")));
    }
    @Test public void previewNeverModifiesInput(){
        byte[] data="Кириллица".getBytes(Charset.forName("windows-1251")),before=data.clone();
        assertNotEquals("Кириллица",ReadingTools.decode(data,"UTF-8"));
        assertEquals("Кириллица",ReadingTools.decode(data,"windows-1251"));
        assertArrayEquals(before,data);
    }
}
