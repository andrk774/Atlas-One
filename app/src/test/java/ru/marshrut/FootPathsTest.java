package ru.marshrut;
import java.io.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class FootPathsTest {
    FootPaths paths()throws Exception{
        String xml="<osm><node id='1' lat='0' lon='0'/><node id='2' lat='0.01' lon='0'/><node id='3' lat='0.01' lon='.01'/>"+
            "<way><nd ref='1'/><nd ref='2'/><nd ref='3'/><tag k='highway' v='footway'/></way>"+
            "<way><nd ref='1'/><nd ref='3'/><tag k='highway' v='residential'/><tag k='access' v='private'/></way></osm>";
        return FootPaths.read(new ByteArrayInputStream(xml.getBytes()));
    }
    @Test public void avoidsPrivateAndRecalculates()throws Exception{
        FootPaths map=paths();
        String out=map.route(new double[]{0,0},new double[]{.01,.01});
        assertTrue(out.contains("2224 м"));assertTrue(out.contains("направо"));
        assertTrue(map.route(new double[]{.01,.01},new double[]{0,0}).contains("налево"));
    }
    @Test(expected=IOException.class)public void outside()throws Exception{paths().route(new double[]{5,5},new double[]{0,0});}

    @Test public void deviationFromPathAndNewStartingPoint()throws Exception{
        assertTrue(Navigator.deviation(.01,0,0,0,.01,.01)>700);
        assertEquals(0,Navigator.deviation(.005,.005,0,0,.01,.01),.01);
        assertTrue(paths().route(new double[]{.01,0},new double[]{.01,.01}).contains("1112 м"));
    }
}
