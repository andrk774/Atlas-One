package ru.fraza;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class Practice34Test {
    @Test public void distinctVideoAndContext(){
        assertNotEquals(SourceLinks.label("content://media/A/movie.mp4"),SourceLinks.label("content://media/B/movie.mp4"));
        assertArrayEquals(new long[]{0,3500},SourceLinks.range(500,8000,2,3));
        assertArrayEquals(new long[]{5000,8000},SourceLinks.range(7000,8000,2,3));
    }
    @Test public void accentAndExplanation(){
        assertEquals("cafe",Neighbors.fold("Café",1));
        assertEquals("café",Neighbors.fold("Café",0));
        assertEquals("еж",Neighbors.fold("Ёж",2));
        assertEquals("ёж",Neighbors.fold("Ёж",1));
        assertEquals("",Neighbors.explain("дождь","ветер",0));
        assertTrue(Neighbors.explain("у дома","возле дома",0).contains("дома"));
    }
    @Test public void skipEmptyCuesAndCompareWords(){
        List<Practice.Cue> items=Practice.subtitles("1\n00:00:03,450 --> 00:00:08,000\nПривет\n\n2\n00:00:11,000 --> 00:01:00,000\n  \n\n");
        assertEquals(1,items.size());
        assertEquals(3450,items.get(0).time);
        assertEquals("Привет",items.get(0).text);
        assertTrue(Practice.differences("Добрый день!","Добрый вечер").contains("вечер → день"));
    }
}
