package ru.volna;

import android.app.*;
import android.app.job.*;
import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.android.controller.ActivityController;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LightTest {
    Context c=RuntimeEnvironment.getApplication();
    LightStore store=new LightStore(c);
    ActivityController<LightActivity> ctrl;
    LightActivity h;
    View root;
    private void start(){
        ctrl=Robolectric.buildActivity(LightActivity.class).setup();h=ctrl.get();
        root=h.findViewById(android.R.id.content);
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(400,java.util.concurrent.TimeUnit.MILLISECONDS);
    }
    @After public void stop(){if(ctrl!=null)ctrl.pause().stop().destroy();}
    private void render(int width,int height,String id)throws Exception{
        root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        root.layout(0,0,width,height);
        String path=System.getenv("SCREENSHOTS");
        if(path==null)return;
        Bitmap bmp=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bmp));
        try(FileOutputStream out=new FileOutputStream(new File(path,id+".png"))){assertTrue(bmp.compress(Bitmap.CompressFormat.PNG,100,out));}
        bmp.recycle();
    }
    @Test public void demoAndButtons()throws Exception{
        start();assertEquals("",h.selected);render(320,700,"light-compact");
        root.findViewWithTag("swatch5").performClick();assertEquals("#9B7CFF",h.scene.hex());
        root.findViewWithTag("apply").performClick();assertTrue(h.report.getText().toString().contains("Демо"));
        root.findViewWithTag("off").performClick();assertFalse(h.power);
        root.findViewWithTag("on").performClick();assertTrue(h.power);
        h.preview(h.scene.effect(2));assertEquals(View.VISIBLE,h.speedLine.getVisibility());
        render(400,1590,"light-full");assertFalse(h.sending.get());assertFalse(h.live.get());
    }
    @Test public void privateRoom(){
        store.put("192.168.0.5","Лента","Кухня");store.put("10.1.2.3","Стол","Кухня");
        store.put("Triones/01:AB:CD:45:67:89","Полка","Зал");
        assertEquals(2,store.rooms().size());assertEquals(2,store.targets("room/Кухня").size());
        assertEquals(3,store.targets("*").size());
        store.put("192.168.0.5","Потолок","Зал");
        assertEquals(1,store.targets("room/Кухня").size());store.remove("10.1.2.3");
        assertTrue(store.targets("room/Кухня").isEmpty());
        store.db.edit().putString("selected","room/Кухня").apply();assertEquals("",store.saved());
        for(String url:new String[]{"example.com","https://host","198.51.100.2","ELK-BLEDOM/bad","10.0.0.255"}){
            try{store.put(url,"A","");fail();}catch(IllegalArgumentException expected){}
        }
    }
    @Test public void oldAddressesAndDemoFallback(){
        store.files.edit().putStringSet("wled.addresses",new HashSet<>(Arrays.asList("192.168.1.100","invalid"))).apply();
        assertEquals(1,store.devices().size());
        assertEquals("",store.saved());assertEquals("192.168.1.100",store.targets("*").get(0));
        store.files.edit().remove("wled.addresses").apply();assertTrue(store.devices().isEmpty());
    }
    @Test public void commandJSON()throws Exception{
        LightScene s=LightScene.initial().color(0x1256FE).effect(3).rate(100).brightness(50);
        JSONObject data=s.wled(),seg=data.getJSONObject("seg");
        assertTrue(data.getBoolean("on"));assertEquals(128,data.getInt("bri"));
        assertEquals(11,seg.getInt("fx"));assertEquals(255,seg.getInt("sx"));
        assertEquals("[[18,86,254]]",seg.getJSONArray("col").toString());assertFalse(seg.has("cct"));
        assertEquals(2700,s.warmth(2700).wled().getJSONObject("seg").getInt("cct"));
        assertEquals(s.title(),LightScene.read(s.json()).title());
        assertTrue(Color.red(LightScene.white(2300))>Color.blue(LightScene.white(2300)));
        assertTrue(Color.red(LightScene.white(9700))<Color.blue(LightScene.white(9700)));
    }
    @Test public void untrustedPromptHasNoTransport()throws Exception{
        LightScene s=LightScene.initial();
        for(String bad:new String[]{"rgb","brightness","speed","effect","kelvin"}){
            try{LightScene.read(s.json().put(bad,12345678));fail();}catch(IllegalArgumentException|JSONException expected){}
        }
        JSONObject obj=LightScene.read(s.json().put("target","1.2.3.4").put("ps",25).put("on",false)).wled();
        assertFalse(obj.has("target"));assertFalse(obj.has("ps"));assertTrue(obj.getBoolean("on"));
        assertEquals(s.title(),LightScene.restore("not a scene").title());
    }
    @Test public void speechPreviewAndCancel()throws Exception{
        start();
        h.tools.text("тёплый белый 40 процентов");
        ((AlertDialog)ShadowDialog.getLatestDialog()).getButton(-1).performClick();
        assertEquals(2700,h.scene.kelvin);assertEquals(40,h.scene.level);assertFalse(h.sending.get());
        assertEquals(2,LightScene.phrase("Радуга",h.scene).fx);
        assertNull(LightScene.phrase("не включай красный",h.scene));
        assertNull(LightScene.phrase("123%",h.scene));assertNull(LightScene.phrase("что-то непонятное",h.scene));
        assertEquals(4500,LightScene.phrase("4500 К",h.scene).kelvin);
    }
    @Test public void negativeAndPowerCommands(){
        assertEquals(0,LightScene.power("не выключи свет"));
        assertEquals(LedBle.OFF,LightScene.power("Выключи свет!"));
        assertEquals(LedBle.ON,LightScene.power("включи подсветку"));
        assertNull(LightScene.phrase("стоп! красный",LightScene.initial()));
        assertNull(LightScene.phrase("отмена, зелёный",LightScene.initial()));
        assertNull(LightScene.phrase("яркость -50%",LightScene.initial()));
    }
    @Test public void manualRGB(){
        start();h.caption.performClick();
        AlertDialog dialog=(AlertDialog)ShadowDialog.getLatestDialog();
        EditText field=dialog.getWindow().getDecorView().findViewWithTag("hex-input");
        field.setText("500, 0, 3");dialog.getButton(-1).performClick();assertTrue(dialog.isShowing());
        field.setText("34,128,255");dialog.getButton(-1).performClick();assertEquals("#2280FF",h.scene.hex());
        assertFalse(h.sending.get());
    }
    @Test public void bluetoothProfiles(){
        LightScene s=LightScene.initial().color(Color.RED).brightness(75);
        List<byte[]> elk=LedBle.commands(LedBle.ELK,0,s);
        assertEquals(3,elk.size());
        assertArrayEquals(new byte[]{126,0,5,3,-1,0,0,0,-17},elk.get(1));assertEquals(75,elk.get(2)[3]);
        assertArrayEquals(new byte[]{-52,36,51},LedBle.commands(LedBle.TRI,2,s).get(0));
        assertArrayEquals(new byte[]{86,-65,0,0,0,-16,-86},LedBle.commands(LedBle.TRI,0,s).get(1));
        try{LedBle.commands(LedBle.ELK,0,s.effect(1));fail();}catch(IllegalArgumentException expected){}
        try{LedBle.commands("random",1,s);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void mixedGroupDoesNotSendPartialEffect(){
        store.put("10.0.0.8","A","Room");store.put("Triones/AB:CD:EF:10:00:99","B","Room");
        start();h.select("*");h.preview(h.scene.effect(2));h.send(0);
        assertFalse(h.sending.get());assertTrue(ShadowDialog.getLatestDialog().isShowing());
    }
    @Test public void necCodes(){
        Set<Integer> codes=new HashSet<>();
        for(int i=0;i<24;i++){
            int[] us=LedRemote.pulse(i);assertEquals(67,us.length);
            assertEquals(9000,us[0]);assertEquals(4500,us[1]);assertEquals(560,us[66]);
            int word=0;for(int n=0;n<32;n++)word=(word<<1)|(us[3+2*n]==1690?1:0);
            assertEquals(0xf7,word>>>16);assertEquals(255,((word>>8)^word)&255);codes.add(word);
            if(i==3)assertEquals(0xf7c03f,word);
        }
        assertEquals(24,codes.size());
    }
    @Test public void presetNames()throws Exception{
        Map<Integer,String> values=LightStore.presets("{\"0\":{},\"251\":{},\"7\":{\"n\":\"Зал\"},\"5\":{}}");
        assertEquals(Arrays.asList(5,7),new ArrayList<>(values.keySet()));assertEquals("Зал",values.get(7));
    }
    @Test public void beatsAndSilence(){
        BeatMeter b=new BeatMeter();short[] frame=new short[320];assertFalse(b.update(frame,320,5));
        Arrays.fill(frame,(short)12000);assertTrue(b.update(frame,320,300));assertFalse(b.update(frame,320,400));
        Arrays.fill(frame,(short)0);for(int i=0;i<16;i++)assertFalse(b.update(frame,320,430+40*i));
        Arrays.fill(frame,(short)13000);assertTrue(b.update(frame,320,1300));
    }
    @Test public void scheduleAndGracePeriod()throws Exception{
        Calendar t=Calendar.getInstance();t.set(2026,5,20,22,30,0);t.set(Calendar.MILLISECOND,0);
        long now=t.getTimeInMillis();
        assertEquals(now+60000,LightJob.next(now,22,31));
        assertEquals(now+86400000L,LightJob.next(now,22,30));
        assertFalse(LightJob.fresh(now-1,now));assertTrue(LightJob.fresh(now+10000,now));assertFalse(LightJob.fresh(now+901000,now));
        try{LightJob.create(c,"",true,8,0);fail();}catch(IllegalArgumentException expected){}
        store.put("192.168.1.6","Зал","");LightJob.create(c,"192.168.1.6",false,23,15);
        assertTrue(store.db.contains("daily0"));
        JobScheduler scheduler=c.getSystemService(JobScheduler.class);
        JobInfo job=scheduler.getPendingJob(LightJob.BASE);assertNotNull(job);assertTrue(job.isPersisted());
        LightJob.cancel(c,0);assertFalse(store.db.contains("daily0"));assertNull(scheduler.getPendingJob(LightJob.BASE));
    }
}
