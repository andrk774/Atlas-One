package ru.reliz;

import android.content.SharedPreferences;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class ReleaseHistoryTest {
    @Test public void sameTagReplacesNotesWithoutRepeatAlert()throws Exception{
        SharedPreferences p=RuntimeEnvironment.getApplication().getSharedPreferences("release-test",0);
        String url="https://github.com/atlas/demo";
        p.edit().putString(url,"1").putString("alert"+url,"2").apply();
        History.save(p,url,new String[]{"2","old"},"a");
        History.save(p,url,new String[]{"2","new"},"b");
        assertFalse(History.notify(p,url,"2"));assertTrue(History.notify(p,url,"3"));
        assertEquals(1,History.archive(p,url).length());
        assertTrue(History.search(p,url,"NEW").contains("new"));
        assertEquals(61000,History.retry("60",1000));
        p.edit().putLong("retry.github",System.currentTimeMillis()+120000).apply();
        assertThrows(java.io.IOException.class,()->History.refresh(p,url));
        assertTrue(History.search(p,url,"").contains("new"));assertTrue(p.contains("error"+url));
        p.edit().putString("skip"+url,"3").apply();
        assertFalse(History.notify(p,url,"3"));assertTrue(History.notify(p,url,"4"));
    }

    @Test public void stableOrPreview()throws Exception{
        org.json.JSONArray list=new org.json.JSONArray();
        list.put(new org.json.JSONObject().put("tag_name","hidden").put("draft",true));
        list.put(new org.json.JSONObject().put("tag_name","v0.33").put("prerelease",true));
        list.put(new org.json.JSONObject().put("tag_name","v0.23"));
        org.junit.Assert.assertEquals("v0.33",Main.select(list,true).getString("tag_name"));
        org.junit.Assert.assertEquals("v0.23",Main.select(list,false).getString("tag_name"));
    }
}
