package ru.marshrut;

import java.io.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class Routes37Test {
    @Test public void twentyTrips()throws Exception{
        // Original public footway in a staircase shape and private shortcuts.
        double[][] p={{0,0},{.001,0},{.001,.001},{.002,.001},{.002,.002}};
        StringBuilder data=new StringBuilder("<osm>");
        for(int i=0;i<5;i++)data.append("<node id='"+(i+1)+"' lat='"+p[i][0]+"' lon='"+p[i][1]+"'/>");
        data.append("<way><nd ref='1'/><nd ref='2'/><nd ref='3'/><nd ref='4'/><nd ref='5'/><tag k='highway' v='footway'/></way>"+
            "<way><nd ref='1'/><nd ref='5'/><tag k='highway' v='service'/><tag k='access' v='private'/></way></osm>");
        FootPaths map=FootPaths.read(new ByteArrayInputStream(data.toString().getBytes("UTF-8")));
        int tested=0;
        for(int i=0;i<5;i++)for(int j=0;j<5;j++)if(i!=j){
            int count=Math.abs(i-j);
            String route=map.route(p[i],p[j]);
            assertTrue(route,route.contains("примерно "+Math.round(111.195*count)+" м "));
            int turns=0;
            for(String row:route.split("\n"))if(row.endsWith("направо")||row.endsWith("налево")){
                int node=i+Integer.signum(j-i)*(++turns);
                assertTrue(row,row.endsWith(((node%2==1)==(j>i))?"направо":"налево"));
            }
            assertEquals(count-1,turns);tested++;
        }
        assertEquals(20,tested);
    }
}
