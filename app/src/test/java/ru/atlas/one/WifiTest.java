package ru.atlas.one;

import android.app.*;
import android.content.Intent;
import android.graphics.Bitmap;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import okhttp3.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.android.controller.ActivityController;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class WifiTest {
    private ActivityController<WifiActivity> controller;
    private WifiActivity activity;
    private View root;
    private void launch() throws Exception {
        controller=Robolectric.buildActivity(WifiActivity.class).setup();
        activity=controller.get();
        root=activity.findViewById(android.R.id.content);
        Thread.sleep(100);OneTest.waitUi();
        OneTest.layout(root,360,800);
    }
    @After public void close(){if(controller!=null)controller.pause().stop().destroy();}
    private AlertDialog dialog(){return (AlertDialog)ShadowDialog.getLatestDialog();}
    @Test public void networkStatus() {
        WifiState s=new WifiState();
        assertEquals("Нет данных",s.route());
        s.known=true;assertEquals("Без сети",s.route());
        s.active=s.wifi=s.on=true;s.mhz=2412;s.rssi=-81;s.portal=true;
        assertEquals("2,4 ГГц",s.band());assertEquals("Слабый",s.signal());
        assertEquals("Нужен вход в сеть",s.status());assertTrue(s.diagnostic().contains("DNS"));
        s.mhz=5955;s.vpn=true;
        assertEquals("6 ГГц",s.band());assertEquals("VPN",s.route());
        assertEquals("",WifiState.safeName("<unknown ssid>"));
        assertEquals("Lab",WifiState.safeName("\"Lab\""));
    }
    @Test public void localHistory() throws Exception {
        launch();
        WifiJournal j=WifiJournal.get(activity.getApplication());
        assertFalse(j.enabled());j.remember("Atlas","5",1);assertEquals(0,j.entries().length());
        assertTrue(j.enable(true));
        for(int i=0;i<38;i++)j.remember("Lab"+i,"5",100+i);
        j.remember("Lab37","5",160);assertEquals(30,j.entries().length());
        assertEquals("Lab37",j.entries().getJSONObject(0).getString("name"));
        assertEquals(3,j.entries().getJSONObject(0).length());
        assertFalse(j.enable(false));j.clear();j.remember("Off","5",200);
        assertEquals(0,j.entries().length());
    }
    @Test public void qrFormats() {
        WifiCode a=WifiCode.parse("WIFI:T:WPA2;S:Кухня\\;A;P:sample12;H:true;;");
        assertEquals("Кухня;A",a.ssid);assertEquals("WPA",a.security);assertTrue(a.hidden);
        assertEquals("SAE",WifiCode.parse("WIFI:T:WPA3;S:Test;P:sample12;;").security);
        assertEquals("nopass",WifiCode.parse("WIFI:S:Free;;").security);
        for(String bad:new String[]{null,"https://example.org","WIFI:S:;","WIFI:S:Name;T:WEP;;",
            "WIFI:S:A;S:B;;","WIFI:S:A;T:WPA;P:abc;;","WIFI:S:A;P:xyz;;","WIFI:S:A;H:maybe;;",
            "WIFI:S:A;E:T;;","WIFI:S:123456789012345678901234567890123;;","WIFI:S:missing"}){
            try{WifiCode.parse(bad);fail();}catch(IllegalArgumentException expected){}
        }
    }
    @Test public void bitmapRoundTrip() throws Exception {
        WifiCode original=new WifiCode("Сеть;,\":\\A","WPA","Demo\\;1234,\":",true);
        Bitmap b=original.bitmap();
        WifiCode scanned=WifiCode.decode(b);
        assertEquals(original.ssid,scanned.ssid);assertTrue(scanned.hidden);assertEquals("WPA",scanned.security);
        assertTrue(b.sameAs(scanned.bitmap()));b.recycle();
    }
    private WifiSpeed fakeSpeed(int bytes){
        return new WifiSpeed(new OkHttpClient.Builder().addInterceptor(chain->{
            assertTrue(chain.request().isHttps());assertEquals("speed.cloudflare.com",chain.request().url().host());
            return new Response.Builder().request(chain.request()).code(200).message("OK")
                .protocol(Protocol.HTTP_1_1).body(ResponseBody.create(MediaType.get("application/octet-stream"),new byte[bytes])).build();
        }).build());
    }
    @Test public void boundedDownload() throws Exception {
        assertTrue(fakeSpeed(WifiSpeed.SIZE).measure().mbps>0);
        WifiSpeed.Result exact=new WifiSpeed.Result(123000000L,1000000000L,WifiSpeed.SIZE);
        assertEquals(123,exact.firstMillis);assertEquals(33.554432,exact.mbps,.000001);
        try{fakeSpeed(511).measure();fail();}catch(IOException expected){}
        WifiSpeed cancelled=fakeSpeed(WifiSpeed.SIZE);cancelled.cancel();
        try{cancelled.measure();fail();}catch(IOException expected){}
    }
    @Test public void systemShareRequiresConfirmation() throws Exception {
        launch();assertNull(Shadows.shadowOf(activity).getNextStartedActivity());
        root.findViewWithTag("system").performClick();assertTrue(dialog().isShowing());
        assertNull(Shadows.shadowOf(activity).getNextStartedActivity());
        dialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();OneTest.waitUi();
        assertEquals(Settings.ACTION_WIFI_SETTINGS,Shadows.shadowOf(activity).getNextStartedActivity().getAction());
    }
    @Test public void privateCreation() throws Exception {
        launch();root.findViewWithTag("create").performClick();AlertDialog edit=dialog();
        assertTrue((edit.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
        View panel=edit.getWindow().getDecorView();
        EditText name=panel.findViewWithTag("name"),secret=panel.findViewWithTag("secret");
        name.setText("AtlasLab");secret.setText("short");
        edit.getButton(AlertDialog.BUTTON_POSITIVE).performClick();assertTrue(edit.isShowing());
        secret.setText("sample12");edit.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        OneTest.waitUi();assertEquals(0,secret.length());assertTrue(dialog().isShowing());
        assertNotNull(dialog().getWindow().getDecorView().findViewWithTag("personalQR"));
        assertTrue((dialog().getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
        controller.pause().stop();assertFalse(dialog().isShowing());controller.destroy();controller=null;
    }
    @Test public void screenStates() throws Exception {
        launch();WifiState s=new WifiState();s.known=true;
        activity.render(s);OneTest.layout(root,360,800);
        OneTest.picture(root,360,800,"wifi-nonet");
        for(String tag:new String[]{"scan","create"}){
            View child=root.findViewWithTag(tag);
            assertTrue(child.getHeight()>=Math.round(72*child.getResources().getDisplayMetrics().density));
        }
        root.findViewWithTag("speed").performClick();assertTrue(dialog().isShowing());dialog().dismiss();
        s.active=s.wifi=s.online=s.on=s.hasInternet=true;
        s.mhz=5180;s.rssi=-52;s.speed=866;s.ip="192.0.2.15";s.gateway="192.0.2.1";s.dns="192.0.2.53";
        activity.render(s);assertEquals(View.VISIBLE,root.findViewWithTag("permission").getVisibility());
        s.ssid="Мастерская";activity.render(s);
        assertEquals(View.GONE,root.findViewWithTag("permission").getVisibility());
        assertEquals(s.ssid,((TextView)root.findViewWithTag("ssid")).getText().toString());
        OneTest.layout(root,360,1000);OneTest.picture(root,360,1000,"wifi-connected");
        OneTest.layout(root,320,640);OneTest.picture(root,320,640,"wifi-small");
        root.findViewWithTag("diagnostic").performClick();assertTrue(dialog().isShowing());dialog().dismiss();
    }
}
