package ru.tools;

import android.content.SharedPreferences;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import java.io.*;
import java.net.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class PanelTest {
    @Test public void onlyChosenFields()throws Exception{
        SharedPreferences p=Hub.prefs(RuntimeEnvironment.getApplication());
        p.edit().clear().putInt("theme",0).putBoolean("lock",true).commit();
        PanelBackup backup=new PanelBackup(new JSONObject().put("package","ru.atlas")
            .put("theme",2).put("size",1).put("english",true).put("lock",false).put("key","ignore"));
        assertEquals(0,p.getInt("theme",-1));assertEquals(3,backup.values.size());
        backup.apply(p,new boolean[]{true,false,true});
        assertEquals(2,p.getInt("theme",-1));assertFalse(p.contains("size"));assertTrue(p.getBoolean("english",false));
        assertTrue(p.getBoolean("lock",false));assertFalse(p.contains("key"));
    }
    @Test public void badBackup()throws Exception{
        for(String invalid:new String[]{"{package:unknown,theme:1}","{package:'ru.atlas',theme:5}",
            "{package:'ru.atlas',english:1}","{package:'ru.atlas',order:'bad'}","{package:'ru.atlas',apiKey:'ignored'}"})
            assertThrows(IOException.class,()->new PanelBackup(new JSONObject(invalid)));
        assertThrows(IOException.class,()->Hub.read(new ByteArrayInputStream(new byte[32769]),32768));
    }
    @Test public void failClosedWithoutVpn()throws Exception{
        android.content.Context c=RuntimeEnvironment.getApplication();
        AiRoute.set(c,true);
        assertNull(AiRoute.vpn(c));
        assertThrows(AiRoute.Offline.class,()->AiRoute.open(c,java.net.URI.create("https://example.org").toURL()));
    }
    @Test public void providersOffline() throws Exception{
        for(int i=0;i<5;i++){
            HttpURLConnection conn=new HttpURLConnection(java.net.URI.create(PanelAi.BASES[i]).toURL()){
                public void connect(){throw new AssertionError("No network");}
                public void disconnect(){}
                public boolean usingProxy(){return false;}
            };
            JSONObject req=PanelAi.request(i,conn,"fixture","model","запрос");
            assertEquals("https",conn.getURL().getProtocol());
            assertEquals("запрос",req.getJSONArray("messages").getJSONObject(0).getString("content"));
            assertEquals(i==4?"fixture":"Bearer fixture",conn.getRequestProperty(i==4?"x-api-key":"Authorization"));
            assertEquals(i==4,req.has("max_tokens"));
            JSONObject response=new JSONObject(i==4?"{stop_reason:end_turn,content:[{type:text,text:ok}]}":
                "{choices:[{finish_reason:stop,message:{content:ok}}]}");
            assertEquals("ok",PanelAi.reply(i,response));
        }
        assertThrows(IOException.class,()->PanelAi.reply(4,new JSONObject("{stop_reason:max_tokens}")));
        assertThrows(IOException.class,()->PanelAi.reply(0,new JSONObject("{choices:[{finish_reason:length}]}")));
    }
}
