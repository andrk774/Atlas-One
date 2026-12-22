package ru.marshrut;
import android.content.*;
import java.io.*;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class Plan34Test {
    final Context ctx=RuntimeEnvironment.getApplication();
    final SharedPreferences prefs=ctx.getSharedPreferences("test34",0);

    @Test public void redactionAndReverse()throws Exception{
        JSONArray a=new JSONArray("[['Старт',55,37,'audio'],['Скрыто',55.01,37.5,'voice'],['Центр',55.5,37.5],['Рядом',56.0001,38],['Дом',56,38]]");
        JSONArray x=Main.select(a,new boolean[]{true,false,true,true,true},true,500);
        assertEquals(1,x.length());assertEquals("Центр",x.getJSONArray(0).getString(0));
        assertEquals(3,Main.select(a,new boolean[]{true,false,true,false,true},false,0).getJSONArray(0).length());
        JSONArray b=Main.reverse(a);
        assertEquals("Дом",b.getJSONArray(0).getString(0));assertEquals("Старт",a.getJSONArray(0).getString(0));
        assertEquals(a.toString(),Main.reverse(b).toString());
    }
    @Test public void staleFixRejected(){
        assertTrue(Navigator.current(4000,5000));
        assertFalse(Navigator.current(5000,4000));assertFalse(Navigator.current(0,30000));assertFalse(Navigator.current(1000,3601000));
    }
}
