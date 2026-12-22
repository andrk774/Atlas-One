package ru.atlas.one;

import android.graphics.*;
import android.net.Uri;
import java.util.*;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class VisionIntegrityTest {
    @Test public void allEightExifTransformsPlaceCornerOnMatchingPixel(){
        Bitmap source=Bitmap.createBitmap(4,3,Bitmap.Config.ARGB_8888);
        source.eraseColor(Color.BLUE);source.setPixel(0,0,Color.RED);source.setPixel(3,0,Color.YELLOW);
        int[][] red={{0,0},{3,0},{3,2},{0,2},{0,0},{2,0},{2,3},{0,3}};
        int[][] yellow={{3,0},{0,0},{0,2},{3,2},{0,3},{2,3},{2,0},{0,0}};
        for(int i=0;i<8;i++){
            Bitmap upright=Vision.orient(source,i+1);
            assertEquals(i>=4?3:4,upright.getWidth());assertEquals(i>=4?4:3,upright.getHeight());
            assertEquals("EXIF "+(i+1),Color.RED,upright.getPixel(red[i][0],red[i][1]));
            assertEquals("EXIF "+(i+1),Color.YELLOW,upright.getPixel(yellow[i][0],yellow[i][1]));
            VisionData.Hit hit=VisionData.project(1,"red",1,new float[]{0,0,1,1},red[i][0],red[i][1],1,1,upright.getWidth(),upright.getHeight());
            assertEquals(red[i][0],hit.left*upright.getWidth(),.0001);
            assertEquals(red[i][1],hit.top*upright.getHeight(),.0001);
        }
    }
    static VisionData sample(){
        VisionData data=new VisionData();data.width=200;data.height=100;data.name="private/folder/фото.jpg";
        data.hits.add(new VisionData.Hit(2,"bicycle",.75f,0,0,.25f,.25f));
        data.hits.add(new VisionData.Hit(2,"bicycle",.50f,.50f,.50f,1,1));
        return data;
    }
    @Test public void storedScoresThresholdAndDescription()throws Exception{
        VisionData data=VisionData.read(sample().save());
        assertEquals(2,data.visible(50).size());assertEquals(1,data.visible(75).size());
        assertTrue(data.description(75,false).contains("вверху слева"));
        assertEquals("Класс №9",VisionData.label(Collections.emptyList(),9));
    }
    @Test public void cocoGroupsAndIndependentEdits()throws Exception{
        VisionData first=sample(),second=sample();second.hits.remove(1);
        List<VisionData> photos=Arrays.asList(first,second);
        VisionData.Group group=VisionData.groups(photos,50).get("bicycle");
        assertEquals(2,group.photos.size());assertEquals(3,group.count);
        JSONObject obj=new JSONObject(VisionData.coco(photos,50));
        assertEquals(2,obj.getJSONArray("images").length());assertFalse(obj.toString().contains("private"));
        assertEquals(3,obj.getJSONArray("annotations").length());
        JSONArray box=obj.getJSONArray("annotations").getJSONObject(0).getJSONArray("bbox");
        assertEquals(50,box.getDouble(2),.001);assertEquals(25,box.getDouble(3),.001);
        first.hits.get(0).rejected=true;first.hits.get(1).edit="wheel";
        assertTrue(first.description(50,true).contains("отклонено"));assertEquals(1,first.visible(50).size());
        assertTrue(first.description(50,true).contains("wheel"));assertEquals("bicycle",second.hits.get(0).title());
        assertEquals(2,new JSONObject(VisionData.coco(photos,50)).getJSONArray("annotations").length());
    }
    @Test public void badThirdFileDoesNotAbortQueue(){
        BatchVision batch=Robolectric.buildActivity(BatchVision.class).setup().get();
        for(int i=0;i<5;i++)batch.files.add(Uri.parse("content://missing.example/photo"+i));
        VisionData original=sample();
        for(int i=0;i<5;i++)batch.results.add(batch.recognize(i,i==2?null:original));
        assertEquals(4,batch.results.stream().filter(x->x.error.isEmpty()).count());
        assertFalse(batch.results.get(2).error.isEmpty());
        batch.results.get(0).hits.get(0).rejected=true;
        assertFalse(batch.results.get(1).hits.get(0).rejected);
        batch.finish();
    }
    @Test public void darkAndSharpFrames(){
        Bitmap photo=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888);
        photo.eraseColor(Color.BLACK);assertTrue(Vision.quality(photo).contains("Темно"));
        photo.eraseColor(Color.GRAY);assertTrue(Vision.quality(photo).contains("фокус"));
        for(int y=0;y<64;y++)for(int x=0;x<64;x++)photo.setPixel(x,y,((x+y)&1)==0?Color.BLACK:Color.WHITE);
        assertEquals("",Vision.quality(photo));
    }
}
