package ru.volna;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.IOException;
public class Catalog37Test {
    @Test public void latestSceneOnly()throws Exception{
        BleQueue q=new BleQueue();
        BleQueue.Ticket old=new BleQueue.Ticket(q),next=new BleQueue.Ticket(q);
        try{old.check();fail();}catch(IOException ok){}
        next.check();next.invalidate();
        try{next.check();fail();}catch(IOException ok){}
        BleQueue.submit("demo",BleQueue.Ticket::check);
    }
    @Test public void privateSummary(){
        Playlist.Audit a=new Playlist.Audit();
        String url="https://example.org/t?key=secret\n";
        assertEquals(2,Playlist.parse(url+"#EXTINF:-1 tvg-id=\"news\",Новости\n"+url+"https://example.org/b\n",null,"",a).size());
        assertEquals(1,a.duplicate);assertEquals(1,a.epg);
        assertFalse(a.summary(2).contains("secret"));
    }
    @org.junit.Test public void bookmarkProtectsOriginalAudioTime(){
        org.junit.Assert.assertTrue(Silence.preserves(15000,15000));
        org.junit.Assert.assertTrue(Silence.preserves(15000,16000));
        org.junit.Assert.assertFalse(Silence.preserves(15000,18500));
        org.junit.Assert.assertFalse(Silence.preserves(-1,0));
    }
}
