package ru.reliz;

import android.content.SharedPreferences;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class Offline37Test {
    @Test public void lastSuccessOnly()throws Exception{
        SharedPreferences p=RuntimeEnvironment.getApplication().getSharedPreferences("offline37",0);
        String url="https://github.com/example/sample";
        assertTrue(History.offline(p,url).contains("ещё нет"));
        p.edit().putString(url,"1").apply();
        History.save(p,url,new String[]{"2","two"},"");
        History.save(p,url,new String[]{"2","corrected"},"");
        p.edit().putString("error"+url,"network").apply();
        assertTrue(History.offline(p,url).contains("corrected"));
        assertEquals(1,History.archive(p,url).length());
        assertEquals("1",p.getString(url,""));
    }
    @Test public void dates(){
        assertEquals("проверьте часы устройства",History.freshness(1001,1000));
        assertEquals("1 дн. назад",History.freshness(1,86400001));
    }
}
