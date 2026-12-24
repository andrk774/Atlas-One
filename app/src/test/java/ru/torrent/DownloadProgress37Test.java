package ru.torrent;

import org.junit.Test;
import static org.junit.Assert.*;

public class DownloadProgress37Test {
    @Test public void newestWins(){
        DownloadProgress totals=new DownloadProgress();
        totals.add("release",30,100);totals.add("release",100,100);totals.add("torrent",70,100);
        totals.add("unknown",10,-1);
        assertEquals("Задач • 3 · 50% известного объёма\nБез размера • 1",totals.summary());
    }
    @Test public void handlesOverflow(){
        DownloadProgress totals=new DownloadProgress();
        totals.add("A",Long.MAX_VALUE,Long.MAX_VALUE);totals.add("B",-1,Long.MAX_VALUE);
        assertTrue(totals.summary().contains("50%"));
    }
}
