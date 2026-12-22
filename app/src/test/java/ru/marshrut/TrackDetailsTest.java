package ru.marshrut;

import android.location.Location;
import org.json.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class TrackDetailsTest {
    @Test public void disconnectedSegmentsAndElevationGapsSurviveExport()throws Exception{
        String input="<gpx><trk><trkseg><trkpt lat='0' lon='0'><ele>104</ele></trkpt><trkpt lat='0' lon='0.001'/></trkseg>"+
            "<trkseg><trkpt lat='0' lon='0.45'><ele>150</ele></trkpt><trkpt lat='0' lon='0.451'><ele>154</ele></trkpt></trkseg></trk></gpx>";
        JSONArray rows=Main.preview(input,"[]").rows;
        assertEquals(4,rows.length());assertFalse(Gpx.linked(rows.getJSONArray(1),rows.getJSONArray(2)));
        assertEquals(222.39,Gpx.cumulative(rows)[3],.1);
        assertTrue(Double.isNaN(Gpx.height(rows.getJSONArray(1))));
        assertTrue(Gpx.summary(rows).contains("Без высоты • 1"));
        String restored=new String(Gpx.track(Main.select(rows,new boolean[]{true,true,true,true},true,0)),"UTF-8");
        assertEquals(2,restored.split("<trkseg>").length-1);
        assertEquals(222.39,Gpx.cumulative(Main.preview(restored,"[]").rows)[3],.1);
        assertEquals(222.39,Gpx.cumulative(Main.reverse(rows))[3],.1);
        assertFalse(new String(Gpx.track(Main.select(rows,new boolean[]{true,true,true,true},false,0)),"UTF-8").contains("<ele>"));
    }
    @Test public void fractionalFinalKilometreUsesInterpolatedPace()throws Exception{
        double longitude=Math.toDegrees(2400.0/6371000);
        String input="<gpx><trk><trkseg><trkpt lat='0' lon='0'><time>2024-03-02T09:00:00Z</time></trkpt>"+
            "<trkpt lat='0' lon='"+longitude+"'><time>2024-03-02T09:12:00Z</time></trkpt></trkseg></trk></gpx>";
        List<Gpx.Split> parts=Gpx.splits(Main.preview(input,"[]").rows);
        assertEquals(3,parts.size());assertEquals(400,parts.get(2).metres,.001);
        for(Gpx.Split split:parts)assertEquals("5:00 мин/км",split.pace());
    }
    @Test public void accuracyThresholdAndCourse(){
        assertEquals(0,Navigator.consecutive(2,20,60,25));
        int count=0;for(int i=0;i<3;i++)count=Navigator.consecutive(count,70,4,45);
        assertEquals(3,count);
        Location fix=new Location("gps");fix.setSpeed(0);fix.setBearing(90);fix.setAccuracy(5);
        assertFalse(Navigator.reliableCourse(fix));fix.setSpeed(3);assertTrue(Navigator.reliableCourse(fix));
        fix.setBearingAccuracyDegrees(70);assertFalse(Navigator.reliableCourse(fix));
    }
    @Test public void ambiguousCoordinatesStayInOriginalOrder(){
        assertNull(Main.swapped("45 60"));assertNull(Main.coordinates("120 42"));
        assertArrayEquals(new double[]{42,120},Main.swapped("120 42"),0);
        assertNull(Main.swapped("200 42"));
    }
    @Test public void tmsExtentAndIndependentRuler()throws Exception{
        Coverage northEast=new Coverage(1,1,1,1,1);
        assertTrue(northEast.contains(55,37));assertFalse(northEast.contains(-55,37));
        assertFalse(northEast.contains(55,-37));
        List<double[]> points=new ArrayList<>();
        for(int n=0;n<4;n++)points.add(new double[]{0,n*.001});
        assertEquals(333.58,RouteMap.rulerLength(points),.1);
        points.remove(3);assertEquals(222.39,RouteMap.rulerLength(points),.1);
    }
    @Test public void mandatoryUnreachableLegIsReported()throws Exception{
        FootPaths graph=new FootPathsTest().paths();
        String directions=graph.via(new JSONArray("[['A',0,0],['B',1,1],['C',0.01,0.01]]"));
        assertTrue(directions.contains("A → B"));assertTrue(directions.contains("B → C"));
        assertTrue(directions.contains("Участок недоступен"));
    }
}
