package ru.volna;
import java.nio.*;
import java.util.*;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class Playback36Test {
    @Test public void repeatedTracksAdvancePastTheSecondOccurrence(){
        Player first=Robolectric.buildActivity(Player.class).get();
        first.uri=android.net.Uri.parse("content://tracks/a");
        JSONArray track=new JSONArray().put("A").put(first.uri.toString());
        JSONArray next=new JSONArray().put("B").put("content://tracks/b");
        first.prefs().edit().putString("queue",new JSONArray().put(track).put(track).put(next).toString()).apply();
        Controls start=new Controls(first);
        assertEquals(0,start.index);
        start.next(1,false);
        android.content.Intent second=Shadows.shadowOf(first).getNextStartedActivity();
        Player player=Robolectric.buildActivity(Player.class,second).get();
        player.uri=android.net.Uri.parse(second.getStringExtra("url"));
        Controls q=new Controls(player);
        assertEquals(1,q.index);
        QueueEditor.Removed before=new QueueEditor.Removed(q,0);
        q.persistQueue();assertEquals(0,q.index);
        before.insert(q,before.at);
        q.persistQueue();assertEquals(1,q.index);
        QueueEditor.Removed current=new QueueEditor.Removed(q,1);
        q.persistQueue();assertEquals(-1,q.index);
        current.insert(q,current.at);
        q.persistQueue();assertEquals(1,new Controls(player).index);
        q.next(1,false);
        assertEquals("content://tracks/b",Shadows.shadowOf(player).getNextStartedActivity().getStringExtra("url"));
    }
    @Test public void speechIsPreserved(){
        Silence.Detector d=new Silence.Detector();
        assertTrue(Silence.Detector.quiet(ByteBuffer.allocate(160)));
        assertFalse(Silence.Detector.quiet(ByteBuffer.allocate(16).putShort(0,(short)-32768)));
        d.sample(10,1010,true);d.sample(1010,1110,false);
        d.sample(1110,3000,true);d.sample(3000,3030,false);
        d.sample(3030,4000,true);d.sample(6000,7000,true);d.finish();
        assertEquals(1,d.spans.size());
        assertEquals(2760,Silence.target(d.spans,1500));
        assertEquals(1200,Silence.target(d.spans,1200));
        assertEquals(5050,Silence.target(d.spans,5050));
    }
    @Test public void separateSegmentsAndConfirmation()throws Exception{
        Map<Integer,LightScene> zones=new TreeMap<>();
        zones.put(4,new LightScene(0xff24bbff,70,0,0,50));
        zones.put(2,new LightScene(0xff554488,40,0,3,55));
        JSONObject state=new JSONObject("{\"seg\":[{\"id\":4},{\"id\":2},{\"id\":9}]}");
        JSONObject cmd=LightZones.command(zones,state);assertFalse(cmd.has("bri"));assertFalse(cmd.has("on"));
        assertEquals(2,cmd.getJSONArray("seg").length());assertTrue(LightZones.matches(zones,cmd));
        LightZones.segment(cmd,4).put("bri",2);assertFalse(LightZones.matches(zones,cmd));
        zones.put(12,LightScene.initial());
        try{LightZones.command(zones,state);fail("missing zone");}catch(JSONException expected){}
    }
    @Test public void undoByEntryIdentity()throws Exception{
        Player player=new Player();player.hidden=true;
        Controls q=new Controls(player);JSONArray first=new JSONArray(),second=new JSONArray();
        q.entries.add(first);q.entries.add(second);q.urls.add("same");q.urls.add("same");q.titles.add("one");q.titles.add("two");
        QueueEditor.Removed r=new QueueEditor.Removed(q,0);
        assertSame(second,q.entries.get(0));r.insert(q,r.at);
        assertSame(first,q.entries.get(0));assertEquals("one",q.titles.get(0));
    }
}
