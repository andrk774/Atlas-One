package ru.marshrut;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.json.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class GpxTest {
    @Test public void roundtrip()throws Exception{
        JSONArray points=new JSONArray().put(new JSONArray().put("Лес & сад").put("53.5").put("-11.7"));
        String xml=new String(Gpx.track(points),"UTF-8");
        JSONArray next=Main.preview(xml,"[]").rows;
        assertEquals(1,next.length());
        assertEquals("Лес & сад",next.getJSONArray(0).getString(0));
        assertEquals(-11.7,next.getJSONArray(0).getDouble(2),.00001);
        assertEquals(1,Main.preview(xml,next.toString()).duplicate);
    }
    @Test(expected=java.io.IOException.class) public void rejectDoctype()throws Exception{
        Gpx.toGeo("<!DOCTYPE gpx><gpx/>");
    }
}
