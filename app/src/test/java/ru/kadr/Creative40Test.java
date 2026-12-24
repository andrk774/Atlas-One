package ru.kadr;

import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import android.graphics.*;
import android.view.*;
import java.util.*;
import java.util.zip.*;
import java.io.*;
import org.json.*;
import static ru.kadr.Folio.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w392dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Creative40Test {
    File root;
    @Before public void setup(){root=RuntimeEnvironment.getApplication().getCacheDir();}
    Folio project(int kind)throws Exception{return Folio.create(root,kind,"Тест");}
    @Test public void revisionArchiveBranchAndBounds()throws Exception{
        Folio f=project(ART);
        File asset=f.asset("png");try(FileOutputStream o=new FileOutputStream(asset)){o.write(5);}
        set(f.layer(),"src",asset.getName());f.save("Кисть");
        f.seek(0);assertFalse(f.layer().has("src"));assertTrue(asset.exists());
        File out=new File(root,"test.zip");f.archive(out);
        try(ZipFile zip=new ZipFile(out)){
            assertNotNull(zip.getEntry("state.json"));assertNotNull(zip.getEntry(asset.getName()));assertEquals(2,zip.size());
        }
        f=Folio.load(f.dir);f.seek(1);assertEquals(asset.getName(),f.layer().getString("src"));
        f.seek(0);f.save("Другая ветка");assertFalse(asset.exists());
        for(int i=0;i<28;i++)f.save("Версия "+i);
        assertEquals(25,Folio.load(f.dir).entries().length);
        Folio test=f;
        assertThrows(IOException.class,()->test.file("../secret.png"));
        assertThrows(IOException.class,()->test.seek(25));
    }
    @Test public void restoreAnotherCopyAndRejectUnexpectedEntries()throws Exception{
        Folio original=project(ART);
        CanvasLab.paint(original,4,Color.GREEN,6,5,Collections.singletonList(new float[]{10,10,1}));
        original.save("Заливка");
        File file=new File(root,"out.zip");original.archive(file);
        Folio a=Restore.unzip(root,new FileInputStream(file));
        assertNotEquals(a.dir,original.dir);
        assertEquals(a.position(),original.position());
        assertEquals(Color.GREEN,CanvasLab.render(a,0).getPixel(20,20));
        a.seek(0);assertEquals(1,Folio.load(original.dir).position());
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(buf)){
            z.putNextEntry(new ZipEntry("state.json"));z.write(original.index.readFully());z.closeEntry();
            z.putNextEntry(new ZipEntry("../bad.png"));z.write(42);z.closeEntry();
        }
        assertThrows(IOException.class,()->Restore.unzip(root,new ByteArrayInputStream(buf.toByteArray())));
        assertFalse(new File(root,"bad.png").exists());
        assertThrows(IOException.class,()->Restore.unzip(root,new ByteArrayInputStream(new byte[0])));
    }
    @Test public void connectedBackgroundDoesNotEatIslands(){
        Bitmap b=Bitmap.createBitmap(20,16,Bitmap.Config.ARGB_8888);b.eraseColor(Color.WHITE);
        for(int y=0;y<16;y++)b.setPixel(9,y,Color.RED);
        CanvasLab.flood(b,2,7,0,50);
        assertEquals(0,b.getPixel(0,0));assertEquals(Color.WHITE,b.getPixel(19,0));assertEquals(Color.RED,b.getPixel(9,8));
        CanvasLab.flood(b,19,7,Color.BLUE,10);assertEquals(Color.BLUE,b.getPixel(10,15));
    }
    @Test public void paintEraseCompositeAndUndo()throws Exception{
        Folio f=project(ART);
        List<float[]> points=Arrays.asList(new float[]{20,100,1},new float[]{270,100,1});
        CanvasLab.paint(f,0,Color.RED,30,10,points);f.save("Перо");
        assertEquals(Color.RED,CanvasLab.render(f,0).getPixel(120,100));
        CanvasLab.paint(f,3,0,50,20,points);f.save("Ластик");
        assertEquals(Color.WHITE,CanvasLab.render(f,0).getPixel(120,100));
        f.seek(1);assertEquals(Color.RED,CanvasLab.render(f,0).getPixel(120,100));
        f.add(obj("name","new"));CanvasLab.paint(f,4,Color.GREEN,5,10,points);
        assertEquals(Color.GREEN,CanvasLab.render(f,0).getPixel(120,100));
        set(f.layer(),"hidden",true);assertEquals(Color.RED,CanvasLab.render(f,0).getPixel(120,100));
    }
    @Test public void allTemplatesAndAnimation()throws Exception{
        Folio f=project(DESIGN);
        for(int i=0;i<6;i++){
            CanvasLab.template(f,i);Bitmap b=CanvasLab.render(f,0);
            assertTrue(f.layers().length()>=2);assertEquals(f.w(),b.getWidth());b.recycle();
        }
        CanvasLab.tween(f,8,40,24,-90);
        assertEquals(9,f.frames().length());assertEquals(40,f.layer().optInt("x"));
        assertEquals(20,f.frames().getJSONObject(4).getJSONArray("layers").getJSONObject(1).getInt("x"));
        assertThrows(IOException.class,()->CanvasLab.tween(f,90,0,0,0));
        assertEquals(9,f.frames().length());
    }
    @Test public void photoFilterCropAndRotate()throws Exception{
        Folio f=project(PHOTO);File src=new File(root,"input.png");
        Bitmap b=Bitmap.createBitmap(400,300,Bitmap.Config.ARGB_8888);b.eraseColor(Color.RED);
        CanvasLab.save(b,src,false);CanvasLab.importPhoto(f,src,true);
        assertEquals(400,f.w());assertEquals(300,f.h());
        set(f.layer(),"filter",1);
        int v=CanvasLab.render(f,0).getPixel(120,100);assertEquals(Color.green(v),Color.red(v));
        CanvasLab.crop(f,1,1,true);assertEquals(300,f.w());assertEquals(400,f.h());
        CanvasLab.crop(f,1,1,false);assertEquals(300,f.h());
        assertEquals(Color.RED,BitmapFactory.decodeFile(src.getPath()).getPixel(0,0));
        assertThrows(Exception.class,()->CanvasLab.decode(new File(root,"missing")));
    }
    @Test public void runwayContractsAndSecretBoundaries()throws Exception{
        for(int i=0;i<5;i++){
            JSONObject b=RunwayDesk.body(i,"Город",RunwayDesk.needsFile(i)?"data:test":null,true);
            assertEquals(RunwayDesk.MODELS[i],b.getString("model"));
            assertEquals(i==1,b.has("referenceImages"));assertEquals(i==3,b.has("promptImage"));
            assertEquals(i==4,b.has("videoUri"));assertFalse(b.has("token"));
            assertEquals(i==2||i==3,b.has("duration"));
        }
        assertThrows(IOException.class,()->RunwayDesk.body(4,"x",null,false));
        assertThrows(IOException.class,()->RunwayDesk.body(0," ",null,false));
        assertThrows(IOException.class,()->RunwayDesk.secure("http://localhost/test"));
        assertThrows(IOException.class,()->RunwayDesk.secure("https://user@somewhere.invalid"));
        assertThrows(IOException.class,()->RunwayDesk.id("../private"));
    }
    static JSONObject clip(String src,boolean sound,int speed,int effect){
        return obj("src",src,"sound",sound,"speed",speed,"effect",effect,"start",100,"duration",2000,"end",1600);
    }
    @Test public void timelineAndInvalidRange()throws Exception{
        Folio f=project(MOVIE);File out=new File(root,"out.mp4");
        assertThrows(IOException.class,()->Montage.video(f,out));
        f.clips().put(clip(f.asset("mp4").getName(),true,50,0));f.clips().put(clip(f.asset("mp4").getName(),false,200,1));
        set(f.doc,"transition",1);
        assertEquals(3.5,Montage.duration(f),.001);
        String cmd=String.join(" ",Montage.video(f,out));
        assertTrue(cmd.contains("xfade=transition=fade"));assertTrue(cmd.contains("atempo=0.500"));
        set(f.clips().getJSONObject(0),"start",1600);
        assertThrows(IOException.class,()->Montage.video(f,out));
    }
    private void shot(Creative c,String name,int width)throws Exception{
        View v=c.scroll;int h=850;
        v.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,width,h);
        assertTrue(c.body.getHeight()>0);
        if(c.page<0){
            for(int index:new int[]{3,5,7}){
                ViewGroup row=(ViewGroup)c.body.getChildAt(index);
                assertTrue(row.getHeight()>=112);
                assertTrue(row.getChildAt(0).isClickable());
                assertTrue(row.getChildAt(2).isClickable());
                assertTrue(row.getChildAt(2).getRight()<=row.getWidth());
            }
        }
        Bitmap b=Bitmap.createBitmap(width,h,Bitmap.Config.ARGB_8888);v.draw(new Canvas(b));
        if(System.getenv("SCREENSHOTS")!=null)
            CanvasLab.save(b,new File(System.getenv("SCREENSHOTS"),"creative-"+name+".png"),false);
        b.recycle();
    }
    @Test public void screens()throws Exception{
        try(ActivityController<Creative> holder=Robolectric.buildActivity(Creative.class).setup()){
            Creative a=holder.get();a.getSharedPreferences("atlas.one.launcher",0).edit().putInt("motion",1).commit();a.home();
            shot(a,"main",392);shot(a,"small",320);
            a.cloud();shot(a,"ai",392);
            for(int kind:new int[]{PHOTO,MOVIE,ART,DESIGN,ANIM}){
                Folio f=project(kind);a.project=f;
                if(kind==MOVIE){for(int i=0;i<3;i++)f.clips().put(clip(f.asset("mp4").getName(),true,100,0));}
                else CanvasLab.template(f,0);
                a.editor(kind==MOVIE?null:CanvasLab.render(f,0));assertEquals(kind,a.page);
                shot(a,"tool"+kind,392);
            }
        }
    }
    static void idle(Creative a)throws Exception{
        long until=System.nanoTime()+12000000000L;
        while(a.busy&&System.nanoTime()<until){
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            Thread.sleep(10);
        }
        assertFalse(a.busy);
    }
    @Test public void galleryAndProjectReopen()throws Exception{
        try(ActivityController<Creative> holder=Robolectric.buildActivity(Creative.class).setup()){
            Creative a=holder.get();
            a.open(PHOTO);
            android.content.Intent picker=Shadows.shadowOf(a).getNextStartedActivity();
            assertEquals(android.content.Intent.ACTION_OPEN_DOCUMENT,picker.getAction());
            assertEquals("image/*",picker.getType());
            android.net.Uri uri=android.net.Uri.parse("content://test.provider/frame");
            ByteArrayOutputStream photo=new ByteArrayOutputStream();
            Bitmap b=Bitmap.createBitmap(380,240,Bitmap.Config.ARGB_8888);b.eraseColor(0xff0d5349);
            assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,photo));
            Shadows.shadowOf(a.getContentResolver()).registerInputStream(uri,new ByteArrayInputStream(photo.toByteArray()));
            a.onActivityResult(Creative.PHOTO_OPEN,android.app.Activity.RESULT_OK,new android.content.Intent().setData(uri));idle(a);
            assertEquals(PHOTO,a.page);assertEquals(380,a.project.w());
            a.change("Фильтр",()->set(a.project.layer(),"filter",4));idle(a);
            assertEquals(4,Folio.load(a.project.dir).layer().getInt("filter"));
            a.back();assertEquals(-1,a.page);
            a.createNew(ART,0);idle(a);
            shot(a,"drawing",392);
            assertTrue(a.art.area.width()>0);
            a.art.onTouchEvent(MotionEvent.obtain(1,1,MotionEvent.ACTION_DOWN,90,100,0));
            a.art.onTouchEvent(MotionEvent.obtain(1,20,MotionEvent.ACTION_UP,270,200,0));idle(a);
            assertTrue(Folio.load(a.project.dir).layer().has("src"));
            a.back();a.projects();idle(a);shot(a,"projects",392);
            assertEquals(PROJECTS,a.page);assertTrue(a.body.getChildCount()>7);
            a.back();a.open(AI);assertEquals(AI,a.page);
        }
    }
    @Test public void exportFixtures()throws Exception{
        if(System.getenv("STUDIO_FIXTURES")==null)return;
        File dir=new File(System.getenv("STUDIO_FIXTURES"));dir.mkdirs();
        Folio f=Folio.create(dir,MOVIE,"Пример");
        for(int i=0;i<3;i++)f.clips().put(clip(f.asset("mp4").getName(),i!=1,new int[]{100,150,75}[i],i+1));
        set(f.doc,"pip",f.asset("mp4").getName());set(f.doc,"pipAt",275);
        set(f.doc,"audio",f.asset("audio").getName());set(f.doc,"audioAt",100);
        JSONObject fixtures=new JSONObject();
        for(int i=0;i<4;i++){
            set(f.doc,"transition",i);
            set(f.doc,"ratio",i%3);
            fixtures.put("mix"+i,new JSONArray(Arrays.asList(Montage.video(f,new File(dir,"mix"+i+".mp4")))));
            fixtures.put("duration"+i,Montage.duration(f));
        }
        f.doc.remove("audio");f.doc.remove("pip");set(f.doc,"transition",0);
        for(int i=0;i<3;i++)set(f.clips().getJSONObject(i),"sound",false);
        fixtures.put("silent",new JSONArray(Arrays.asList(Montage.video(f,new File(dir,"silent.mp4")))));
        Folio anim=project(ANIM);CanvasLab.template(anim,2);CanvasLab.tween(anim,7,40,0,40);
        for(int i=0;i<8;i++){
            Bitmap b=CanvasLab.render(anim,i);
            CanvasLab.save(b,new File(dir,String.format(Locale.ROOT,"frame-%03d.png",i)),false);b.recycle();
        }
        for(String ext:new String[]{"mp4","gif"})fixtures.put(ext,new JSONArray(Arrays.asList(Montage.animation(dir,8,new File(dir,"test."+ext)))));
        try(FileWriter writer=new FileWriter(new File(dir,"commands.json"))){writer.write(fixtures.toString());}
    }
}
