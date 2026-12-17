package ru.atlas;

import java.io.IOException;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,35,36})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class LightsTest {
    @Test public void localControllersOnly() throws Exception {
        for(String ip:new String[]{"192.168.1.10","10.0.1.5","172.16.4.6","172.31.0.2"})
            assertEquals(ip,Lights.local(ip).getHostAddress());
        for(String bad:new String[]{"192.168.1.255","192.168.01.5","172.32.0.1","203.0.113.4","192.168.1.300","host.local","127.0.0.1"})
            try{Lights.local(bad);fail();}catch(IOException expected){}
    }
    @Test public void statePowerAndBrightness() throws Exception {
        assertNull(Lights.command(0,0));
        assertTrue(Lights.command(1,0).getBoolean("on"));
        assertFalse(Lights.command(2,0).getBoolean("on"));
        for(int percent=1;percent<=100;percent++){
            JSONObject set=Lights.command(3,percent);assertTrue(set.getBoolean("on"));
            assertEquals(Math.round(percent*255f/100),set.getInt("bri"));
        }
        for(int bad:new int[]{-1,0,101})try{Lights.command(3,bad);fail();}catch(IOException expected){}
    }
    @Test public void storedPresetSelection() throws Exception {
        for(int i=1;i<=250;i++)assertEquals(i,Lights.command(4,i).getInt("ps"));
        for(int bad:new int[]{-1,0,251})try{Lights.command(4,bad);fail();}catch(IOException expected){}
    }
}
