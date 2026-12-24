package ru.volna;

import android.bluetooth.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.US_ASCII;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import static ru.volna.JblProfile.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w392dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SpeakerTest {
    @Test public void proProfileMatching(){
        for(int i=1;i<15;i++){
            String name=MixState.MODELS[i];
            assertEquals(i,model("JBL "+name.replace(" ","-")));
            assertEquals(i,SpeakerLink.match("Мой зал",name,"Harman International"));
            assertEquals(0,SpeakerLink.match(name,"Unknown","JBL"));
            assertEquals(0,SpeakerLink.match(name,name,"NotJBL"));
            assertTrue(check(i,KEYS[i]).contains("Совпадает"));
            assertFalse(check(i,"").contains("Совпадает"));
            assertTrue(presets(i).length>=6);
        }
        assertEquals(0,SpeakerLink.match("PRX ONE","JBL EON710",""));
        assertEquals(2,model("JBL EON ONE MKII"));
        assertEquals(0,model("My JBL EON710 Dock"));
        assertEquals(0,model(null));
    }
    @Test public void consumerAndProAreSeparate(){
        int count=0;
        for(int i=0;i<3;i++)for(String s:CONSUMER[i].split(" ")){
            assertEquals(GENERATIONS[i],generation("JBL "+s));
            assertEquals(0,SpeakerLink.match(s,"PRX ONE","JBL"));
            assertEquals(0,model(s));count++;
        }
        assertEquals(17,count);assertEquals("Connect+",generation("JBL Charge 4"));
        assertEquals("PartyBoost",generation("Flip 6"));assertEquals("",generation("Flip 60"));
    }
    @Test public void versionsCompareNumbersNotStrings(){
        assertEquals(1,compare("v5.10.0","5.9.9.9"));
        assertEquals(0,compare("FW 5.3.2.0","5.3.2"));
        assertTrue(check(1,"5.3.2").contains("более новая"));
        assertTrue(tws(1,"5.3.1").contains("нужна"));
        assertTrue(tws(1,"5.3.2").contains("соответствует"));
        assertTrue(tws(7,"9.9.9").contains("Нет подтверждения"));
        assertNull(version(""));assertNull(version("a5.3.2"));assertNull(version("1.2.3.4.5"));
        assertThrows(IllegalArgumentException.class,()->compare("","5.2.1"));
        assertEquals("",text(new byte[]{1,2,3}));
    }
    @Test public void documentationDetectionHasUnknownState(){
        String link="/en-US/site_elements/pro-connect-app-v3-release-notes";
        assertTrue(SpeakerDesk.publication(link).contains("3.0"));
        assertTrue(SpeakerDesk.publication(link+link.replace("v3","v3-1")).contains("3.1"));
        assertTrue(SpeakerDesk.publication("<html>Error</html>").contains("не удалось"));
    }
    static byte[] hex(String h){
        byte[] out=new byte[h.length()/2];
        for(int i=0;i<out.length;i++)out[i]=(byte)Integer.parseInt(h.substring(i*2,i*2+2),16);
        return out;
    }
    @Test public void independentPacketVectorsAndCorruption(){
        assertArrayEquals(hex("aaf11f090014003ebf"),query(7,STATUS));
        assertArrayEquals(hex("aaef1f0a0014010105a0"),setting(7,STATUS,1));
        byte[] ok=hex("aaf21f09001401ff61");
        assertArrayEquals(new byte[]{1},response(ok,STATUS));
        assertNull(response(ok,PROGRAM));assertNull(response(Arrays.copyOf(ok,8),STATUS));
        for(int i=0;i<ok.length;i++){byte[] changed=ok.clone();changed[i]^=1;assertNull(response(changed,STATUS));}
        assertEquals("5.1.5.0",text(response(hex("aafd1f0f0007352e312e352e302ef6"),FIRMWARE)));
    }
    @Test public void restrictWritesByModelAndSetting(){
        for(int i=1;i<=14;i++){
            int m=i;
            assertEquals(direct(i)?1:10,setting(i,STATUS,1).length);
            assertThrows(IllegalArgumentException.class,()->setting(m,STATUS,2));
            assertThrows(IllegalArgumentException.class,()->setting(m,PROGRAM,presets(m).length));
            for(int k:new int[]{GAIN,POLARITY,FIRMWARE,555})
                assertThrows(IllegalArgumentException.class,()->setting(m,k,0));
        }
        assertThrows(IllegalArgumentException.class,()->setting(0,STATUS,1));
        assertThrows(IllegalArgumentException.class,()->setting(6,LED,0));
        assertThrows(IllegalArgumentException.class,()->query(1,STATUS));
        assertEquals(10,setting(7,BOOST,1).length);
        assertEquals(10,setting(11,POWER,0).length);
        assertEquals(1,setting(6,-1,1).length);
        assertEquals(-1,scalar(2,PROGRAM,new byte[]{1,2}));
        assertEquals(-1,scalar(14,GAIN,new byte[]{54}));
        assertEquals(53,scalar(14,GAIN,new byte[]{53}));
    }
    @Test public void directFieldsValidateSizesAndChannelLimits(){
        byte[] levels={32,64,64,64,64,32,32,25,0,0,0,0,1,0,0,0};
        String s=describe(1,VOLUME,levels);
        assertTrue(s.contains("64/64"));assertTrue(s.contains("25/25"));assertTrue(s.contains("Mute"));
        levels[7]=26;assertEquals("",describe(1,VOLUME,levels));
        assertEquals("",describe(2,VOLUME,levels));assertEquals("",describe(3,AFS,new byte[2]));
        assertTrue(describe(6,VOLUME,new byte[]{32,36,36,1,0,0}).contains("36/36"));
        assertTrue(describe(2,TWS,new byte[14]).contains("канал"));
        assertEquals("",describe(2,TWS,new byte[15]));
    }
    @Test public void readBackAndNoWriteWithoutConnection(){
        SpeakerLink link=new SpeakerLink(RuntimeEnvironment.getApplication(),null,"PRX ONE",()->{});
        SpeakerLink.Step eq=new SpeakerLink.Step(SpeakerLink.READ,PRO,EQ,STATUS,0);
        link.verifyKey=STATUS;link.verifyValue=1;link.accept(eq,new byte[]{0});
        assertTrue(link.notice.contains("Не совпало"));assertFalse(link.writable(STATUS));
        link.verifyKey=STATUS;link.accept(eq,new byte[]{1});assertTrue(link.notice.contains("подтвердила"));
        link.set(STATUS,0);assertTrue(link.operations.isEmpty());
        link.close();assertTrue(link.values.isEmpty());assertFalse(link.wanted);
    }
    @Test public void disconnectClearsQueueAndBoundsRetries(){
        SpeakerLink link=new SpeakerLink(RuntimeEnvironment.getApplication(),null,"PRX 912",()->{});
        link.wanted=true;link.verifyKey=PROGRAM;link.queryStep(STATUS);
        for(int n:new int[]{2,4,8}){
            link.fail("Разрыв");assertTrue(link.message.contains("через "+n+" с"));
            assertTrue(link.operations.isEmpty());assertEquals(0,link.verifyKey);
        }
        link.fail("Разрыв");assertFalse(link.wanted);assertEquals(3,link.attempt);
        link.close();link.retry=false;link.wanted=true;link.fail("Разрыв");assertFalse(link.wanted);
    }
    static void render(View v,String name,int w,int h)throws Exception{
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);
        if(System.getenv("SCREENSHOTS")==null)return;
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        try(FileOutputStream out=new FileOutputStream(new File(System.getenv("SCREENSHOTS"),"speaker-"+name+".png"))){
            v.draw(new Canvas(b));assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));
        }finally{b.recycle();}
    }
    @Test public void fourPagesAndNoAutomaticConnection()throws Exception{
        try(ActivityController<SpeakerDesk> c=Robolectric.buildActivity(SpeakerDesk.class).setup()){
            SpeakerDesk d=c.get();
            for(int i=0;i<4;i++){
                d.root.findViewWithTag("section"+i).performClick();assertEquals(i,d.page);
                if(i==3){d.manual=2;d.typed="5.2.4.0";d.draw(true);}
                render(d.root,"page"+i,392,846);
                render(d.root,"small"+i,320,640);
                assertTrue(d.nav.getChildAt(6).getRight()<=d.nav.getWidth());
                assertTrue(d.scroll.getHeight()>0);
            }
            assertNull(d.scan);assertNull(d.checking);assertTrue(d.links.isEmpty());
            assertEquals(2,d.permissions().length);
            c.pause().stop();assertFalse(d.shown);
        }
    }
    @Test public void lightThemeAndDuplicateDevices()throws Exception{
        RuntimeEnvironment.getApplication().getSharedPreferences("library",0).edit().putInt("style",11).apply();
        try(ActivityController<SpeakerDesk> c=Robolectric.buildActivity(SpeakerDesk.class).setup()){
            SpeakerDesk d=c.get();assertTrue(Color.luminance(d.BG)>.5);render(d.root,"light",392,846);
            BluetoothDevice test=d.getSystemService(BluetoothManager.class).getAdapter().getRemoteDevice("02:00:00:00:00:01");
            d.add(test,"Watch",-40,false);assertTrue(d.found.isEmpty());
            d.add(test,"JBL EON710",-48,false);d.add(test,"JBL EON710",-46,true);assertEquals(1,d.found.size());
            assertNull(d.picked);assertTrue(d.links.isEmpty());
        }
    }
}
