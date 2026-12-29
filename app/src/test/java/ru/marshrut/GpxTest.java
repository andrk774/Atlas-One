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
    @Test public void utf8BomPreservesTimestampsAndSeparateSegments()throws Exception{
        String first="<trkseg><trkpt lat='10' lon='5'><time>2024-02-02T00:00:00Z</time></trkpt></trkseg>";
        String second="<trkseg><trkpt lat='20' lon='5'/></trkseg>";
        JSONArray rows=Main.preview("\ufeff<gpx><trk>"+first+second+"</trk></gpx>","[]").rows;
        assertEquals(2,rows.length());
        assertNotEquals(Long.MIN_VALUE,Gpx.time(rows.getJSONArray(0)));
        assertFalse(Gpx.linked(rows.getJSONArray(0),rows.getJSONArray(1)));
    }
}
