package ru.atlas.one.net;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w392dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Network45Test {
    InetAddress local,remote;
    @Before public void init()throws Exception{
        local=InetAddress.getByName("192.0.2.10");remote=InetAddress.getByName("203.0.113.8");
        MonitorService.live=null;MonitorService.running=false;
    }
    @After public void clear(){MonitorService.live=null;MonitorService.running=false;}
    private byte[] packet(int proto,int port,byte[] payload){
        return Frames.make(local,remote,49152,port,proto,5,15,24,payload);
    }
    private byte[] dns(String host)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        out.write(new byte[]{0,1,1,0,0,1,0,0,0,0,0,0});
        for(String s:host.split("\\.")){out.write(s.length());out.write(s.getBytes(StandardCharsets.US_ASCII));}
        out.write(new byte[]{0,0,1,0,1});return packet(17,53,out.toByteArray());
    }
    private byte[] hello(String host){
        byte[] name=host.getBytes(StandardCharsets.US_ASCII);
        int n=name.length;
        ByteBuffer b=ByteBuffer.allocate(61+n);
        b.put((byte)22).putShort((short)0x303).putShort((short)(56+n)).putInt(0x01000000+52+n).putShort((short)0x303);
        b.position(43);b.put((byte)0).putShort((short)2).putShort((short)0x1301).put((byte)1).put((byte)0);
        b.putShort((short)(9+n)).putShort((short)0).putShort((short)(5+n)).putShort((short)(3+n)).put((byte)0).putShort((short)n).put(name);
        return packet(6,443,b.array());
    }
    private void add(Trace t,byte[] frame,int direction,long time){
        t.add(Packet.parse(frame),frame,time,direction,frame.length,"");
    }
    private byte[] file(Trace t,boolean ng)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();Pcap.write(out,t.snapshot(),ng);return out.toByteArray();
    }
    private Trace read(byte[] file)throws Exception{return Pcap.read(new ByteArrayInputStream(file));}
    @Test public void dnsAndSniEnforceOnlySuffixes()throws Exception{
        Rules rules=new Rules("example.org, *.пример.рф","23, 21",false,"12");
        assertEquals(12L<<20,rules.threshold);
        Packet q=Packet.parse(dns("A.example.ORG"));
        assertEquals("a.example.org",q.name);assertEquals("DNS",q.type());
        assertFalse(rules.deny(q).isEmpty());
        assertTrue(rules.deny(Packet.parse(dns("notexample.org"))).isEmpty());
        Packet tls=Packet.parse(hello("test.example.org"));assertEquals("TLS",tls.type());assertEquals("test.example.org",tls.name);
        assertFalse(rules.deny(tls).isEmpty());assertTrue(tls.detail.contains("ClientHello"));
        assertFalse(rules.deny(Packet.parse(dns("xn--e1afmkfd.xn--p1ai"))).isEmpty());
        assertFalse(rules.deny(Packet.parse(packet(6,21,new byte[0]))).isEmpty());
        assertTrue(rules.deny(Packet.parse(packet(17,443,new byte[0]))).isEmpty());
        assertFalse(new Rules("","",true,"0").deny(q).isEmpty());
    }
    @Test public void invalidRules(){
        for(String p:new String[]{"-1","0","65536","3.5","x"})assertThrows(IllegalArgumentException.class,()->new Rules("",p,false,"0"));
        for(String h:new String[]{"https://a.b","*.","test","x..ru"})assertThrows(IllegalArgumentException.class,()->new Rules(h,"",false,"0"));
        assertThrows(IllegalArgumentException.class,()->new Rules("","",false,"1048577"));
    }
    @Test public void classifyRisksAndUnknowns()throws Exception{
        assertTrue(Packet.parse(packet(6,23,new byte[0])).risk().contains("Telnet"));
        assertTrue(Packet.parse(packet(6,80,new byte[0])).risk().contains("HTTP"));
        assertTrue(Packet.parse(packet(6,443,new byte[0])).risk().isEmpty());
        byte[] bad=dns("test.invalid");bad[30]=(byte)128;bad[31]=3;
        assertTrue(Packet.parse(bad).risk().contains("DNS"));
        bad[40]=(byte)192;assertEquals("",Packet.parse(bad).name);
        byte[] fragmented=packet(17,123,new byte[5]);fragmented[6]=32;
        assertTrue(Packet.parse(fragmented).fragment);assertEquals(0,Packet.parse(fragmented).dport);
    }
    @Test public void ipv6WithExtensionAndChecksums()throws Exception{
        InetAddress a=InetAddress.getByName("2001:db8::123"),b=InetAddress.getByName("2001:db8::345");
        byte[] raw=Frames.make(a,b,1001,1002,17,0,0,0,new byte[7]);
        assertEquals(0,Frames.checksum(raw,8,raw.length,17+15));
        byte[] v=new byte[raw.length+8];System.arraycopy(raw,0,v,0,40);System.arraycopy(raw,40,v,48,15);
        v[6]=60;v[40]=17;v[5]=23;Packet p=Packet.parse(v);assertEquals(48,p.transport);assertEquals(1002,p.dport);
        assertEquals(1001,Packet.parse(Frames.reply(p,0,0,0,new byte[1])).dport);
        v[41]=(byte)255;assertNull(Packet.parse(v));
    }
    @Test public void privacyAndLimitsOnce()throws Exception{
        Trace t=new Trace("not.in.summary",true,"active");t.limit=100;AtomicInteger alerts=new AtomicInteger();t.onLimit=alerts::incrementAndGet;
        byte[] q=dns("patient.example.org");
        for(int i=0;i<3456;i++)add(t,q,Trace.OUT,i*1000000L);
        assertEquals(1,alerts.get());assertEquals(3000,t.snapshot().size());assertEquals(456,t.discarded);
        assertEquals(q.length,t.chart(false)[2][59]);assertEquals(q.length,t.chart(false)[2][0]);
        assertEquals(28,t.snapshot().get(0).ip.length);
        assertFalse(t.report().contains("patient"));assertFalse(t.report().contains(t.label));
        assertFalse(t.report().contains("192.0.2."));assertFalse(t.report().contains("49152"));
        Trace again=read(file(t,true));assertTrue(again.records.getFirst().info.partial);
        assertEquals("",again.records.getFirst().info.name);assertEquals(q.length*3000,again.sent);
    }
    @Test public void filesPreserveUsAndFlow()throws Exception{
        Trace t=new Trace("X",false,"test");byte[] q=dns("example.org");
        long when=1756789012345678L;
        add(t,q,Trace.OUT,when);
        add(t,Frames.reply(Packet.parse(q),0,0,0,new byte[21]),Trace.IN,when+12345);
        assertEquals(1,Trace.flows(t.snapshot()).size());assertEquals(2,Trace.flows(t.snapshot()).get(0).count);
        for(boolean ng:new boolean[]{true,false}){
            byte[] raw=file(t,ng);Trace r=read(raw);assertEquals(2,r.total);
            assertEquals(when,r.records.getFirst().us);assertEquals(when+12345,r.records.getLast().us);
            assertEquals(ng?t.sent:0,r.sent);assertEquals(ng?0:t.sent+t.received,r.unknown);
            assertArrayEquals(q,r.records.getFirst().ip);
            assertThrows(IOException.class,()->read(Arrays.copyOf(raw,raw.length-1)));
            if(ng){raw[raw.length-1]=3;assertThrows(IOException.class,()->read(raw));}
        }
    }
    @Test public void bigEndianNanoEthernetVlanAndNg()throws Exception{
        byte[] q=dns("example.org");
        int n=q.length+18;
        ByteBuffer b=ByteBuffer.allocate(40+n);
        b.putInt(0xa1b23c4d).putInt(0x00020004).putLong(0).putInt(65535).putInt(1);
        b.putInt(123).putInt(456789000).putInt(n).putInt(n).put(new byte[12]).putInt(0x81000001).putShort((short)0x800).put(q);
        Trace r=read(b.array());assertEquals(123456789L,r.records.getFirst().us);assertEquals("example.org",r.records.getFirst().info.name);
        int size=32+((q.length+3)&~3);
        ByteBuffer g=ByteBuffer.allocate(60+size);
        g.putInt(Pcap.SHB).putInt(28).putInt(Pcap.BOM).putInt(65536).putLong(-1).putInt(28);
        g.putInt(1).putInt(32).putInt(101<<16).putInt(65535).putInt(0x90001).putInt(9<<24).putInt(0).putInt(32);
        g.putInt(6).putInt(size).putInt(0).putLong(123456789000L).putInt(q.length).putInt(q.length).put(q);
        g.putInt(g.capacity()-4,size);
        assertEquals(123456789L,read(g.array()).records.getFirst().us);
    }
    @Test public void rejectCorruptLengthsAndRandomTruncation()throws Exception{
        byte[] q=hello("example.org");for(int i=0;i<=q.length;i++)Packet.parse(Arrays.copyOf(q,i));
        Random r=new Random(45);
        for(int i=0;i<5000;i++){byte[] b=new byte[r.nextInt(256)];r.nextBytes(b);Packet.parse(b);}
        for(int len:new int[]{0,7,12,Integer.MAX_VALUE,-1,10000000}){
            byte[] b=ByteBuffer.allocate(16).putInt(Pcap.SHB).putInt(len).putInt(Pcap.BOM).array();
            assertThrows(IOException.class,()->read(b));
        }
        assertThrows(IOException.class,()->read(new byte[0]));
    }
    @Test public void backgroundNotInferredWhenUnavailable(){
        Usage.Row row=new Usage.Row(123);
        row.add(11,13,android.app.usage.NetworkStats.Bucket.STATE_ALL);assertFalse(row.state);
        row.add(12,14,android.app.usage.NetworkStats.Bucket.STATE_DEFAULT);
        row.add(5,6,android.app.usage.NetworkStats.Bucket.STATE_FOREGROUND);
        assertTrue(row.state);assertEquals(26,row.bg);assertEquals(61,row.sum());
    }
    private static View find(View v,String s){
        if(v instanceof TextView&&((TextView)v).getText().toString().equals(s))return v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
            View match=find(((ViewGroup)v).getChildAt(i),s);if(match!=null)return match;
        }
        return null;
    }
    private void shot(Analyzer a,String name)throws Exception{
        View v=a.findViewById(android.R.id.content);
        v.measure(View.MeasureSpec.makeMeasureSpec(392,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(820,View.MeasureSpec.EXACTLY));
        v.layout(0,0,392,820);Shadows.shadowOf(Looper.getMainLooper()).idle();
        Bitmap b=Bitmap.createBitmap(392,820,Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));
        if(System.getenv("SCREENSHOTS")!=null)try(FileOutputStream out=new FileOutputStream(new File(System.getenv("SCREENSHOTS"),name+".png"))){
            assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));
        }
        b.recycle();
    }
    private Trace fixture()throws Exception{
        Trace t=new Trace("Пример",false,"Тест");
        long us=1736712000000000L;
        for(int i=0;i<60;i++){
            int n=(int)(300+150*Math.sin(i*.5)+30*Math.cos(i*.87)+800*Math.exp(-Math.pow((i-17)/3.,2))+620*Math.exp(-Math.pow((i-40)/5.,2)));
            byte[] data=packet(6,443,new byte[100+(int)(n*.28+60*Math.sin(i*.35))]);
            add(t,data,Trace.OUT,us);
            add(t,Frames.reply(Packet.parse(data),45,123,24,new byte[n]),Trace.IN,us+2100);
            us+=1000000;
        }
        add(t,dns("cdn.example.org"),Trace.OUT,us-500000);
        add(t,hello("cdn.example.org"),Trace.OUT,us-120000);
        return t;
    }
    @Test public void importJournalTabsAndRedaction()throws Exception{
        byte[] example=file(fixture(),true);
        if(System.getenv("SCREENSHOTS")!=null)try(FileOutputStream out=new FileOutputStream(new File(System.getenv("SCREENSHOTS"),"example.pcapng"))){out.write(example);}
        try(ActivityController<Analyzer> ctl=Robolectric.buildActivity(Analyzer.class).setup()){
            Analyzer a=ctl.get();View root=a.findViewById(android.R.id.content);
            assertNotNull(find(root,"Выбрать приложение"));assertFalse(MonitorService.running);
            a.onActivityResult(451,Activity.RESULT_CANCELED,null);assertFalse(MonitorService.running);
            Uri uri=Uri.parse("content://local/trace");
            Shadows.shadowOf(a.getContentResolver()).registerInputStream(uri,new ByteArrayInputStream(example));
            a.onActivityResult(453,Activity.RESULT_OK,new Intent().setData(uri));
            for(int i=0;i<80&&find(root,"Посмотреть журнал")==null;i++){
                Thread.sleep(15);Shadows.shadowOf(Looper.getMainLooper()).idle();
            }
            assertNotNull(find(root,"Посмотреть журнал"));assertFalse(MonitorService.running);
            shot(a,"network");
            find(root,"Посмотреть журнал").performClick();shot(a,"history");
            for(String tab:new String[]{"Пакеты","DNS","TLS","Сигналы","Блокировки","TCP","UDP","Связи"}){
                find(root,tab).performClick();
                if(tab.equals("DNS")||tab.equals("TLS"))assertNotNull(find(root,"cdn.example.org"));
            }
            find(root,"Правила").performClick();shot(a,"rules");
            find(root,"Приложения").performClick();find(root,"Файлы").performClick();
            assertNotNull(find(root,"Сохранить PCAPNG"));shot(a,"files");
            find(root,"Просмотреть сводку").performClick();
            android.app.AlertDialog d=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            assertNotNull(d);d.dismiss();assertNull(MonitorService.live);
        }
    }
    @Test public void consentIsRequiredEvenForDirectLaunch(){
        try(ActivityController<Analyzer> ctl=Robolectric.buildActivity(Analyzer.class).setup()){
            Analyzer a=ctl.get();
            assertThrows(IllegalStateException.class,()->MonitorService.begin(a,a.getPackageName(),new Rules("","",false,"0"),true));
            assertFalse(MonitorService.running);assertNull(MonitorService.live);
        }
    }
    @Test public void dnsRefusalAndPurge()throws Exception{
        byte[] query=dns("ad.example.org");
        byte[] answer=Relay.refused(Packet.parse(query),query);
        Packet reply=Packet.parse(answer);
        assertEquals(53,reply.sport);assertEquals(49152,reply.dport);
        assertEquals("Ответ · RCODE 5",reply.detail);assertEquals("ad.example.org",reply.name);
        assertNull(Relay.refused(reply,answer));
        Trace t=fixture();MonitorService.live=t;MonitorService.running=true;
        MonitorService.clear();assertEquals(122,t.snapshot().size());
        MonitorService.running=false;MonitorService.clear();assertTrue(t.snapshot().isEmpty());assertNull(MonitorService.live);
    }
    @Test public void notificationChannelsAndTokenGate(){
        org.robolectric.android.controller.ServiceController<MonitorService> service=Robolectric.buildService(MonitorService.class).create();try{
            MonitorService s=service.get();
            MonitorService.channels(s);
            android.app.NotificationManager nm=s.getSystemService(android.app.NotificationManager.class);
            assertNotNull(nm.getNotificationChannel(MonitorService.ACTIVE));
            assertNotNull(nm.getNotificationChannel(MonitorService.LIMIT));
            assertEquals(android.app.Service.START_NOT_STICKY,s.onStartCommand(new Intent("invalid"),0,1));
            assertNull(MonitorService.live);assertFalse(MonitorService.running);
        }finally{service.destroy();}
    }
    @Test @Config(sdk={26,28,35},qualifiers="w320dp-h600dp-port-mdpi")
    @GraphicsMode(GraphicsMode.Mode.LEGACY)
    public void smallDisplayAndOfflineControls(){
        try(ActivityController<Analyzer> ctl=Robolectric.buildActivity(Analyzer.class).setup()){
            Analyzer a=ctl.get();View root=a.findViewById(android.R.id.content);
            for(String s:new String[]{"Обзор","Правила","Журнал","Файлы"}){
                assertTrue(find(root,s).performClick());
                root.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(600,View.MeasureSpec.EXACTLY));
                root.layout(0,0,320,600);
                assertTrue(find(root,s).getMeasuredHeight()>=48);
            }
            assertFalse(MonitorService.running);
        }
    }
}
