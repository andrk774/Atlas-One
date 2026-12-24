package ru.volna;

import android.bluetooth.*;
import android.os.Looper;
import java.util.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowBluetoothGatt;
import static ru.volna.JblProfile.*;

/** Simulated Android callbacks only. Does not use a physical radio or contact any server. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,shadows=SpeakerTransportTest.Transport.class,qualifiers="w392dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class SpeakerTransportTest {
    @Implements(BluetoothGatt.class)
    public static class Transport extends ShadowBluetoothGatt {
        BluetoothGattService pro;
        int writes;
        byte[] sent;
        @Implementation protected BluetoothGattService getService(UUID id){return pro!=null&&pro.getUuid().equals(id)?pro:null;}
        @Implementation protected boolean readCharacteristic(BluetoothGattCharacteristic c){return true;}
        @Implementation protected boolean setCharacteristicNotification(BluetoothGattCharacteristic c,boolean enabled){return true;}
        @Implementation protected int writeDescriptor(BluetoothGattDescriptor d,byte[] v){return 0;}
        @Implementation protected int writeCharacteristic(BluetoothGattCharacteristic c,byte[] v,int kind){
            writes++;sent=v.clone();return 0;
        }
    }
    SpeakerLink link;
    SpeakerLink.Callback cb;
    BluetoothGatt g;
    Transport io;
    BluetoothGattCharacteristic field;
    void init(SpeakerDesk d,String model,UUID id,int mode){
        BluetoothDevice dev=d.getSystemService(BluetoothManager.class).getAdapter().getRemoteDevice("02:00:00:00:00:01");
        link=new SpeakerLink(d,dev,model,d::notifyUi);
        cb=link.new Callback();g=ShadowBluetoothGatt.newInstance(dev);io=org.robolectric.shadow.api.Shadow.extract(g);
        io.pro=new BluetoothGattService(PRO,BluetoothGattService.SERVICE_TYPE_PRIMARY);
        field=new BluetoothGattCharacteristic(id,mode,0);io.pro.addCharacteristic(field);
        link.live=g;link.wanted=true;d.links.add(link);d.picked=link;
    }
    void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
    @Test public void directReadSettingAndRealisticCallbackOrder()throws Exception{
        try(ActivityController<SpeakerDesk> c=Robolectric.buildActivity(SpeakerDesk.class).setup()){
            SpeakerDesk d=c.get();
            init(d,"JBL EON710",EQ,BluetoothGattCharacteristic.PROPERTY_READ|BluetoothGattCharacteristic.PROPERTY_WRITE);
            cb.onServicesDiscovered(g,0);idle();assertFalse(link.writable(STATUS));assertEquals(0,io.writes);
            cb.onCharacteristicRead(g,field,new byte[]{0},0);idle();
            assertTrue(link.writable(STATUS));assertFalse(link.writable(PROGRAM));
            link.set(STATUS,1);assertEquals(1,io.writes);assertArrayEquals(new byte[]{1},io.sent);
            assertFalse(link.values.containsKey(STATUS));
            cb.onCharacteristicWrite(g,field,0);idle();assertFalse(link.ready);
            cb.onCharacteristicRead(g,field,new byte[]{1},0);idle();assertTrue(link.ready);
            assertEquals(Integer.valueOf(1),link.values.get(STATUS));
            assertTrue(link.notice.contains("подтвердила"));assertEquals(1,io.writes);
            d.go(1);SpeakerTest.render(d.root,"simulated",392,846);
            c.pause().stop();assertNull(link.live);assertFalse(link.wanted);assertTrue(io.isClosed());
            cb.onCharacteristicRead(g,field,new byte[]{0},0);idle();assertTrue(link.values.isEmpty());
        }
    }
    @Test public void disallowedWriteAndRejectedRead(){
        try(ActivityController<SpeakerDesk> c=Robolectric.buildActivity(SpeakerDesk.class).setup()){
            init(c.get(),"PRX ONE",EQ,BluetoothGattCharacteristic.PROPERTY_READ);
            cb.onServicesDiscovered(g,0);idle();cb.onCharacteristicRead(g,field,new byte[]{0},0);idle();
            assertFalse(link.writable(STATUS));link.set(STATUS,1);assertEquals(0,io.writes);
            link.refresh();cb.onCharacteristicRead(g,field,new byte[]{1},5);idle();
            assertTrue(link.values.isEmpty());assertFalse(link.writable(STATUS));assertTrue(link.notice.contains("ограничен"));
        }
    }
    @Test public void framedRequestEarlyNotificationAndTimeout(){
        try(ActivityController<SpeakerDesk> c=Robolectric.buildActivity(SpeakerDesk.class).setup()){
            init(c.get(),"PRX 908",BUS,BluetoothGattCharacteristic.PROPERTY_NOTIFY|BluetoothGattCharacteristic.PROPERTY_WRITE);
            BluetoothGattDescriptor descriptor=new BluetoothGattDescriptor(CCC,0);field.addDescriptor(descriptor);
            cb.onServicesDiscovered(g,0);idle();assertEquals(0,io.writes);
            cb.onDescriptorWrite(g,descriptor,0);idle();assertEquals(1,io.writes);
            cb.onCharacteristicChanged(g,field,SpeakerTest.hex("aafd1f0f0007352e312e352e302ef6"));idle();
            assertEquals("",link.firmware);
            cb.onCharacteristicWrite(g,field,0);idle();assertEquals("5.1.5.0",link.firmware);
            assertArrayEquals(query(7,STATUS),io.sent);
            cb.onCharacteristicWrite(g,field,0);idle();
            cb.onCharacteristicChanged(g,field,new byte[]{1});idle();assertFalse(link.values.containsKey(STATUS));
            cb.onCharacteristicChanged(g,field,SpeakerTest.hex("aaf21f09001401ff61"));idle();
            assertEquals(Integer.valueOf(1),link.values.get(STATUS));
            assertArrayEquals(query(7,PROGRAM),io.sent);
            cb.onCharacteristicWrite(g,field,0);idle();link.timeout.run();
            assertFalse(link.values.containsKey(PROGRAM));assertArrayEquals(query(7,LED),io.sent);
            cb.onCharacteristicWrite(g,field,5);idle();assertTrue(link.ready);assertFalse(link.writable(LED));
        }
    }
    @Test public void routeFromAudioCenter(){
        try(ActivityController<Home> c=Robolectric.buildActivity(Home.class).setup()){
            Home h=c.get();h.openAudioCenter();h.center.root.findViewWithTag("page1").performClick();
            h.center.root.findViewWithTag("jbl-desk").performClick();
            assertEquals(SpeakerDesk.class.getName(),Shadows.shadowOf(h).getNextStartedActivity().getComponent().getClassName());
        }
    }

    @Test public void portableFramesWithSeparateNotifyAndWrite()throws Exception{
        try(ActivityController<SpeakerDesk> c=Robolectric.buildActivity(SpeakerDesk.class).setup()){
            SpeakerDesk d=c.get();
            init(d,"JBL Flip 6",PortableProfile.TX,BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE);
            io.pro=new BluetoothGattService(PortableProfile.SERVICE,BluetoothGattService.SERVICE_TYPE_PRIMARY);
            io.pro.addCharacteristic(field);
            BluetoothGattCharacteristic rx=new BluetoothGattCharacteristic(PortableProfile.RX,BluetoothGattCharacteristic.PROPERTY_NOTIFY,0);
            BluetoothGattDescriptor descriptor=new BluetoothGattDescriptor(CCC,0);rx.addDescriptor(descriptor);
            io.pro.addCharacteristic(rx);
            cb.onServicesDiscovered(g,0);idle();assertEquals(0,io.writes);
            cb.onDescriptorWrite(g,descriptor,0);idle();assertArrayEquals(SpeakerTest.hex("aa1100"),io.sent);
            cb.onCharacteristicWrite(g,field,0);idle();
            cb.onCharacteristicChanged(g,rx,SpeakerTest.hex("aa120a0142204f44cb45014600"));idle();
            assertEquals("Flip 6",link.info.type);assertArrayEquals(SpeakerTest.hex("aa4100"),io.sent);
            cb.onCharacteristicChanged(g,rx,SpeakerTest.hex("aa4203010203"));idle();
            cb.onCharacteristicWrite(g,field,0);idle();assertEquals("1.2.3",link.firmware);
            assertTrue(link.writable(PortableProfile.CHANNEL));assertFalse(link.writable(STATUS));
            link.set(PortableProfile.CHANNEL,1);assertArrayEquals(SpeakerTest.hex("aa1503014601"),io.sent);
            cb.onCharacteristicWrite(g,field,0);idle();assertArrayEquals(SpeakerTest.hex("aa1100"),io.sent);
            cb.onCharacteristicWrite(g,field,0);idle();assertFalse(link.ready);
            cb.onCharacteristicChanged(g,rx,SpeakerTest.hex("aa120a0142204f44cb45014601"));idle();
            assertTrue(link.ready);assertTrue(link.notice.contains("подтвердила"));
            assertEquals(1,link.info.channel);d.go(1);SpeakerTest.render(d.root,"portable-simulation",392,945);
            link.set(PortableProfile.CHANNEL,2);cb.onCharacteristicWrite(g,field,0);idle();
            cb.onCharacteristicWrite(g,field,0);idle();
            cb.onCharacteristicChanged(g,rx,SpeakerTest.hex("aa120a0242204f44cb45014602"));idle();
            assertFalse(link.writable(PortableProfile.CHANNEL));assertNull(link.info);
        }
    }
}
