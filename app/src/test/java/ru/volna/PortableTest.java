package ru.volna;

import android.bluetooth.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import java.util.*;
import static ru.volna.JblProfile.*;
import static ru.volna.PortableProfile.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w392dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PortableTest {
    @Test public void advertisementIsNotAuthorization(){
        assertEquals("Flip 6",advertised(new byte[]{0x4f,0x20,0},false));
        assertEquals("",advertised(new byte[]{0x4f,0x20,0},true));
        assertEquals("",advertised(new byte[]{-4,0x1e,0},false));
        assertEquals("",advertised(new byte[]{0x4f},false));
        assertEquals("",advertised(null,false));assertEquals("",product(0xffff));
        Set<String> models=new HashSet<>();int codes=0;
        for(int i=0;i<=65535;i++)if(!product(i).isEmpty()){
            assertFalse(generation(product(i)).isEmpty());models.add(product(i));codes++;
        }
        assertEquals(17,models.size());assertEquals(24,codes);
    }
    @Test public void batteryChargingChannelAndPlayback(){
        Info p=parse(SpeakerTest.hex("0342204f430144cb450146014701c1034a424c"));
        assertNotNull(p);assertEquals(75,p.battery);assertTrue(p.charging);assertEquals(1,p.channel);
        assertEquals("JBL",p.name);assertEquals("Flip 6",p.type);assertEquals(3,p.index);
        assertEquals(1,p.linked);assertEquals(1,p.source);
        assertTrue(agrees(p,"JBL Flip6","Speaker","Flip 6"));assertFalse(agrees(p,"Charge 3"));
        assertFalse(agrees(p,"PRX 908"));
        assertEquals(-1,parse(SpeakerTest.hex("0142204f447f")).battery);
    }
    @Test public void malformedValuesDoNotEnableControls(){
        for(String x:new String[]{"","00","0144ff","0042ff","014222224601","0042204f4604","0042204f46014602",
                "0042204fc1ff","0042204f48ff","0042204f49ff"})assertNull(x,parse(SpeakerTest.hex(x)));
        assertNull(payload(new byte[]{-86,18,4,0},INFO));
        assertNull(payload(new byte[]{-86,18,1,0},VERSION));
        assertArrayEquals(new byte[]{0},payload(new byte[]{-86,18,1,0},CHANNEL));
        assertThrows(IllegalArgumentException.class,()->channel(-1,1));
        assertThrows(IllegalArgumentException.class,()->channel(2,3));
        assertThrows(IllegalArgumentException.class,()->request(0x99));
        assertEquals("1.2.240",revision(new byte[]{1,2,-16}));assertEquals("3.4",revision(new byte[]{0x34}));
        assertEquals("",revision(new byte[0]));
    }
    @Test public void scannerUpdatesDeduplicatesAndFilters()throws Exception{
        try(ActivityController<SpeakerDesk> c=Robolectric.buildActivity(SpeakerDesk.class).setup()){
            SpeakerDesk d=c.get();BluetoothAdapter a=d.getSystemService(BluetoothManager.class).getAdapter();
            BluetoothDevice dev=a.getRemoteDevice("02:00:00:00:00:01");
            d.add(dev,"JBL",0,false);d.add(dev,"JBL Flip 6",-87,false,true,"Flip 6");
            d.add(dev,"JBL Flip 6",-57,false,true,"Flip 6");
            d.add(a.getRemoteDevice("02:00:00:00:00:02"),"JBL PRX 908",-82,true);
            assertEquals(2,d.found.size());SpeakerDesk.Found f=d.found.get(dev.getAddress());
            assertEquals(-57,f.power);assertEquals("JBL Flip 6",f.label);
            assertTrue(f.matches(2));assertTrue(f.matches(3));assertFalse(f.matches(1));
            d.go(0);SpeakerTest.render(d.root,"scan-simulation",392,900);
            d.filter=1;d.draw(true);assertTrue(d.links.isEmpty());
        }
    }
    @Test public void offlinePairCheckAndSplitChannels()throws Exception{
        assertTrue(pair(4,"6.2.9.0",4,"6.2.9.0").contains("совпадают"));
        assertTrue(pair(4,"6.2.9.0",4,"6.1.0.0").contains("не пройден"));
        assertTrue(pair(4,"6.2.9.0",5,"6.2.9.0").contains("разных моделей"));
        assertTrue(pair(7,"9.9.9",7,"9.9.9").contains("нет подтверждения"));
        assertTrue(pair(1,"",1,"").contains("Уточните"));
        Info a=parse(SpeakerTest.hex("0142204f4601")),b=parse(SpeakerTest.hex("0242204f4602"));
        assertTrue(SpeakerDesk.portablePair(a,b).contains("Каналы разделены"));
        b.channel=1;assertTrue(SpeakerDesk.portablePair(a,b).contains("не разделены"));
        b.type="Flip 4";assertTrue(SpeakerDesk.portablePair(a,b).contains("Разные поколения"));
        try(ActivityController<SpeakerDesk> c=Robolectric.buildActivity(SpeakerDesk.class).setup()){
            SpeakerDesk d=c.get();Arrays.fill(d.pairModels,4);Arrays.fill(d.pairVersions,"6.2.9.0");d.go(2);
            SpeakerTest.render(d.root,"pair",392,900);assertNull(d.checking);
        }
    }
    @Test public void newControlsAreBoundedAndRestricted(){
        assertEquals(0,db(1,0,32));assertEquals(56,db(1,1,64));assertEquals(0,db(1,7,25));
        assertEquals(12,db(14,0,53));assertThrows(IllegalArgumentException.class,()->db(14,0,54));
        assertEquals(10,setting(12,DELAY,50).length);
        assertThrows(IllegalArgumentException.class,()->setting(13,DELAY,10));
        assertThrows(IllegalArgumentException.class,()->setting(12,DELAY,51));
        assertThrows(IllegalArgumentException.class,()->setting(11,QUIET,1));
        assertEquals(10,setting(14,QUIET,1).length);assertEquals(51,SpeakerDesk.choices(12,DELAY).length);
        assertEquals(3,SpeakerDesk.choices(0,CHANNEL).length);
    }
    @Test public void versionSortingAndOrigin(){
        String template="/site_elements/pro-connect-app-v";
        String html=template+"3-9-release-notes "+template+"3-10-2-release-notes "+template+"3-10-1-release-notes";
        assertEquals("3-10-2",SpeakerDesk.latestCode(html));
        assertTrue(SpeakerDesk.publication(html).contains("3.10.2"));
        assertTrue(SpeakerDesk.docLink("3-10-2").startsWith("https://jblpro.com/en-US/"));
        assertThrows(IllegalArgumentException.class,()->SpeakerDesk.docLink("../path"));
        assertEquals("",SpeakerDesk.latestCode(template+"3-release-notes-copy"));
        assertEquals("",SpeakerDesk.latestCode(template+"9999999-release-notes"));
    }
    @Test public void retryCapAndSessionHistory(){
        SpeakerLink s=new SpeakerLink(RuntimeEnvironment.getApplication(),null,"PRX 912",()->{});
        s.reconnectLimit=1;s.wanted=true;s.fail("Обрыв");assertTrue(s.wanted);assertEquals(1,s.attempt);
        s.fail("Обрыв");assertFalse(s.wanted);
        for(int i=0;i<12;i++)s.record("Событие "+i);
        assertEquals(8,s.history.size());assertTrue(s.history.getFirst().endsWith("Событие 4"));
        long old=s.generationId;s.close();assertTrue(s.generationId>old);
    }
}
