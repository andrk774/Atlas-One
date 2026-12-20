package ru.volna;

import android.graphics.*;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.content.SharedPreferences;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.AudioDeviceInfoBuilder;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w392dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AudioCenterTest {
    ActivityController<Home> owner;
    Home home;
    AudioCenter panel;
    @Before public void open(){
        owner=Robolectric.buildActivity(Home.class).setup();
        home=owner.get();home.openAudioCenter();panel=home.center;
    }
    @After public void close(){owner.close();}
    void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(350,TimeUnit.MILLISECONDS);}
    void screenshot(String name,int width,int height)throws Exception{
        View v=panel.root;
        v.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        v.layout(0,0,width,height);
        assertTrue(panel.tabs[2].getRight()<=width);
        if(System.getenv("SCREENSHOTS")==null)return;
        Bitmap b=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        try(FileOutputStream out=new FileOutputStream(new File(System.getenv("SCREENSHOTS"),"audio-"+name+".png"))){
            v.draw(new Canvas(b));assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));
        }finally{b.recycle();}
    }
    @Test public void views()throws Exception{
        idle();
        assertTrue(panel.isShowing());panel.presets[0].performClick();
        screenshot("sound",392,820);screenshot("small",320,640);
        Shadows.shadowOf(panel.manager).setOutputDevices(Arrays.asList(
            AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER).build(),
            AudioDeviceInfoBuilder.newBuilder().setType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP).build()));
        panel.tabs[1].performClick();assertEquals(1,panel.page);
        screenshot("devices",392,820);
        panel.tabs[2].performClick();assertEquals(2,panel.page);screenshot("check",392,820);
        panel.tabs[0].performClick();assertEquals(0,panel.page);
    }
    @Test public void profilesAndEditsPersist(){
        panel.setProfile("Наушники 1");panel.presets[2].performClick();
        assertEquals(2,new AudioTuning(home.prefs(),"Наушники 1").current());
        panel.bands[3].onKeyDown(KeyEvent.KEYCODE_DPAD_UP,new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_UP));
        int adjusted=panel.bands[3].value;assertEquals(0,adjusted);
        panel.tuning.space=42;panel.tuning.balance=21;panel.apply(false);
        panel.setProfile("Наушники 2");panel.presets[3].performClick();assertEquals(0,panel.tuning.space);
        panel.setProfile("Наушники 1");assertEquals(-1,panel.tuning.current());
        assertEquals(adjusted,panel.bands[3].value);assertEquals(42,panel.tuning.space);
        assertEquals(21,panel.tuning.balance);
        panel.preset(-1);assertArrayEquals(new int[10],panel.tuning.bands);
    }
    @Test public void bluetoothIdentityAndMigration(){
        String id=Extras.bluetoothId("AA:12:34:56:78:9B");
        assertEquals(id,Extras.bluetoothId("aa:12:34:56:78:9b"));
        assertFalse(id.contains("AA:12"));assertNotEquals(id,Extras.bluetoothId("AA:12:34:56:78:9C"));
        assertEquals("Общий",Extras.bluetoothId("02:00:00:00:00:00"));
        assertEquals("Общий",Extras.bluetoothId(null));
        SharedPreferences db=home.prefs();
        db.edit().putString(Extras.binding("old"),"Наушники 1").putInt("delayold",75)
            .putString("eq:old","[5]").putInt("pan:old",33).apply();
        Extras.migrateBluetooth(db,"old",id);
        assertEquals("Наушники 1",Extras.resolveProfile(db,id));
        db.edit().remove(Extras.binding(id)).apply();
        Extras.migrateBluetooth(db,"old",id);
        assertEquals(id,Extras.resolveProfile(db,id));
        assertEquals(75,db.getInt("delay"+id,0));
        AudioTuning t=new AudioTuning(db,id);
        assertEquals(5,t.bands[0]);assertEquals(33,t.balance);
    }
    @Test public void storedSettingsAreBounded(){
        SharedPreferences prefs=home.prefs();
        prefs.edit().putString("eq","[100,-35,3]").putInt("pan:jack",-500).putInt("space:jack",120).apply();
        AudioTuning t=new AudioTuning(prefs,"jack");
        assertArrayEquals(new int[]{20,-20,3,0,0,0,0,0,0,0},t.bands);
        assertEquals(-100,t.balance);assertEquals(100,t.space);
        assertEquals(0,AudioTuning.attenuation(-20),0.01);
        assertEquals(-6.02,AudioTuning.attenuation(50),0.02);
        assertEquals(-80,AudioTuning.attenuation(100),0.01);
        prefs.edit().putString("eq:jack","broken").apply();
        assertArrayEquals(new int[10],new AudioTuning(prefs,"jack").bands);
    }
    @Test public void testSignalAndMic(){
        for(int ch=0;ch<2;ch++){
            short[] samples=AudioProbe.tone(ch);assertEquals(66150,samples.length);
            long peak=0;
            for(int i=0;i<samples.length;i+=2){
                assertEquals(0,samples[i+1-ch]);peak=Math.max(peak,Math.abs(samples[i+ch]));
            }
            assertTrue(peak>2000&&peak<=3000);
            assertEquals(0,samples[ch]);assertEquals(0,samples[samples.length-2+ch]);
        }
        assertEquals(0,AudioProbe.level(new short[128],128));
        assertEquals(100,AudioProbe.level(new short[]{-32768,32767},2));
    }
    @Test public void chargeDataIsNeverInvented(){
        assertEquals(0,BatteryRead.parse(new byte[]{0}));assertEquals(100,BatteryRead.parse(new byte[]{100}));
        assertEquals(-1,BatteryRead.parse(new byte[]{101}));assertEquals(-1,BatteryRead.parse(new byte[]{-1}));
        assertEquals(-1,BatteryRead.parse(null));assertEquals(-1,BatteryRead.parse(new byte[]{1,2}));
        assertFalse(AudioCenter.chargeLabel(-1).contains("%"));assertFalse(AudioCenter.chargeLabel(null).contains("%"));
        assertTrue(AudioCenter.bluetooth(AudioDeviceInfo.TYPE_BLE_SPEAKER));
        assertFalse(AudioCenter.bluetooth(AudioDeviceInfo.TYPE_WIRED_HEADSET));
    }
    @Test public void rhythmHasCooldown(){
        Rhythm.Detector d=new Rhythm.Detector();byte[] data=new byte[32];
        assertFalse(d.beat(data,1000));Arrays.fill(data,(byte)90);
        assertTrue(d.beat(data,1001));assertFalse(d.beat(data,1350));
        assertTrue(d.beat(data,1650));
    }
    @Test @Config(sdk={26,28,31,33,36}) @GraphicsMode(GraphicsMode.Mode.LEGACY)
    public void dismissOnBackground(){
        panel.select(1);panel.select(2);panel.select(0);
        owner.pause().stop();idle();assertFalse(panel.isShowing());assertFalse(panel.listening);
    }
}
