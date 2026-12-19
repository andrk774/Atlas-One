package ru.volna;

import android.content.SharedPreferences;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class AudioAndLight28Test {
    @Test public void profilesAreIndependent(){
        SharedPreferences p=RuntimeEnvironment.getApplication().getSharedPreferences("library",0);
        p.edit().putString(Extras.binding("A"),"Игры").putString(Extras.binding("B"),"Кино").putString("lastManual","Музыка").commit();
        assertEquals("Игры",Extras.resolveProfile(p,"A"));assertEquals("Кино",Extras.resolveProfile(p,"B"));
        assertEquals("Музыка",Extras.resolveProfile(p,"Общий"));
        assertEquals("Нет данных",AudioCenter.chargeLabel(-1));assertEquals("Нет данных",AudioCenter.chargeLabel(null));
    }
    @Test public void mixedResultsInRoom()throws Exception{
        JSONObject sent=new LightScene(0xff0040ab,70,0,0,5).wled();
        JSONObject ok=new JSONObject(sent.toString());ok.put("seg",new JSONArray().put(ok.getJSONObject("seg")));
        assertTrue(LightScene.confirmed(sent,ok));
        ok.getJSONArray("seg").getJSONObject(0).getJSONArray("col").getJSONArray(0).put(0,10);
        assertFalse(LightScene.confirmed(sent,ok));assertFalse(LightScene.confirmed(sent,new JSONObject()));
    }
}
