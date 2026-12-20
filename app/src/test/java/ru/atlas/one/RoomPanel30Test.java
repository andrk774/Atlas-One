package ru.atlas.one;

import android.app.AlertDialog;
import android.content.*;
import java.io.IOException;
import java.util.*;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RoomPanel30Test {
    private Context c;
    private RoomDevice wled,tled,aqara,bridge;
    private final String host="https://home.example:8123";
    @Before public void setup()throws Exception{
        c=RuntimeEnvironment.getApplication();
        wled=new RoomDevice(RoomDevice.Link.WLED,"WLED","Кухня","Подсветка","","192.168.1.2");
        tled=new RoomDevice(RoomDevice.Link.MQTT,"TLED","Кухня","Стол",host,"kitchen/led/set");
        aqara=new RoomDevice(RoomDevice.Link.HA,"Aqara","Кухня","Реле",host,"switch.relay");
        bridge=new RoomDevice(RoomDevice.Link.HA,"Home Assistant","Кухня","Люстра",host,"light.kitchen");
    }
    @Test public void roomPersistenceAndSharedAddressBook()throws Exception{
        for(RoomDevice d:Arrays.asList(wled,tled,aqara,bridge)){d.save(c);d.save(c);}
        assertEquals(4,RoomDevice.groups(c).get("Кухня").size());
        assertTrue(ru.atlas.Lights.controllers(c).contains(wled.address));
        c.getSharedPreferences("lighting",0).edit().putString("zone:"+wled.address,"Зал").apply();
        assertEquals(1,RoomDevice.groups(c).get("Зал").size());
        assertEquals(3,RoomDevice.groups(c).get("Кухня").size());
        wled.remove(c);assertFalse(RoomDevice.groups(c).containsKey("Зал"));
        assertFalse(ru.atlas.Lights.controllers(c).contains(wled.address));
        bridge.remove(c);assertEquals(2,RoomDevice.groups(c).get("Кухня").size());
        assertFalse(SettingsTransfer.exportData(c,true,true).toString().contains("home.example"));
    }
    @Test public void mixedGroupConfirmsPerDevice()throws Exception{
        List<String> paths=new ArrayList<>();
        String result=RoomControl.group(Arrays.asList(wled,tled,aqara,bridge),true,(device,path,body)->{
            paths.add(path);
            if(device==wled){assertTrue(body.getBoolean("on"));throw new IOException();}
            if(device==tled){
                assertEquals("ON",body.getString("payload"));assertFalse(body.getBoolean("retain"));
                assertEquals(tled.address,body.getString("topic"));return null;
            }
            if(body!=null){assertEquals(device.address,body.getString("entity_id"));return null;}
            return new JSONObject().put("state",device==aqara?"off":"on");
        });
        assertEquals(Arrays.asList("/json/state","services/mqtt/publish","services/switch/turn_on",
            "states/switch.relay","services/light/turn_on","states/light.kitchen"),paths);
        assertTrue(result.contains("Подсветка · Нет подтверждения"));
        assertTrue(result.contains("Стол · Сервер принял"));
        assertTrue(result.contains("Реле · Состояние отличается"));
        assertTrue(result.contains("Люстра · Включено"));
        assertTrue(RoomControl.apply(tled,null,(device,path,body)->{fail();return null;}).contains("недоступно"));
    }
    @Test public void boardProtocolUsesOnlyFixedRouteAndBoolean()throws Exception{
        for(String board:new String[]{"Arduino","ESP32","Raspberry Pi"}){
            RoomDevice d=new RoomDevice(RoomDevice.Link.HTTPS,board,"Мастерская","Реле","https://board.example","");
            for(Boolean power:new Boolean[]{null,true,false}){
                String status=RoomControl.apply(d,power,(device,path,body)->{
                    assertEquals("/api/atlas/state",path);
                    if(power==null)assertNull(body);
                    else{assertEquals(1,body.length());assertEquals(power,body.get("on"));}
                    return new JSONObject().put("on",power!=null&&power);
                });
                assertEquals(Boolean.TRUE.equals(power)?"Включено":"Выключено",status);
            }
            assertTrue(RoomControl.apply(d,true,(device,path,body)->new JSONObject().put("on","true")).contains("Нет подтверждения"));
        }
    }
    @Test public void rejectBadProfilesAndWrongSession()throws Exception{
        for(String bad:new String[]{"http://home.example","https://home.example/path","https://a@b","https://ha:99999","https://a?x=y","https://a#b"})
            try{HomeLink.origin(bad);fail();}catch(IOException expected){}
        for(String entity:new String[]{"light.","light.a/b","light.all?foo","script.host","switch.a\nb"})
            assertFalse(RoomDevice.entity(entity));
        assertFalse(RoomDevice.topic("home/+/cmd"));assertFalse(RoomDevice.topic("home/#"));
        try{new RoomDevice(RoomDevice.Link.WLED,"WLED","Зал","Лента","","8.8.8.8");fail();}catch(IOException ok){}
        RoomControl.Session other=new RoomControl.Session("https://other.example","test-value");
        String result=RoomControl.group(Arrays.asList(bridge,tled),true,RoomControl.network(other));
        assertFalse(result.contains("test-value"));assertTrue(result.contains("Подключите Home Assistant"));
        RoomControl.Session ended=new RoomControl.Session(host,"session-value");ended.close();
        assertFalse(ended.active());
        assertTrue(RoomControl.group(Collections.singletonList(bridge),true,RoomControl.network(ended))
            .contains("Подключите Home Assistant"));
    }
    @Test public void panelOpensLocally()throws Exception{
        for(RoomDevice d:Arrays.asList(wled,tled,aqara,bridge))d.save(c);
        Intent intent=new Intent(c,Hub.class).putExtra("home",true);
        try(var controller=Robolectric.buildActivity(Hub.class,intent).setup()){
            OneTest.waitUi();
            AlertDialog dialog=(AlertDialog)ShadowDialog.getLatestDialog();
            assertTrue(dialog.isShowing());assertEquals(4,dialog.getListView().getCount());
            assertNull(Shadows.shadowOf(controller.get()).getLastRequestedPermission());
            ChoiceTest.draw(dialog,354,740,"rooms-30");
            ChoiceTest.choose(dialog,0);
            AlertDialog room=ChoiceTest.shown();
            assertEquals(9,room.getListView().getCount());ChoiceTest.draw(room,354,740,"room-controls-30");
            room.cancel();
        }
    }
}
