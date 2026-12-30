package ru.kadr;

import android.content.*;
import android.net.Uri;
import android.graphics.*;
import android.view.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import java.io.*;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.Assert.*;
import static ru.kadr.CutPlan.*;
import static ru.kadr.Folio.*;
import static ru.kadr.Creative40Test.idle;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w392dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Edit44Test {
    File root;
    Folio f;
    @Before public void init()throws Exception{
        root=RuntimeEnvironment.getApplication().getCacheDir();
        f=Folio.create(root,MOVIE,"Дорога в горах");
    }
    JSONObject movie(int speed,boolean reverse)throws Exception{
        JSONObject clip=obj("src",f.asset("mp4").getName(),"duration",3500,"start",100,"end",3100,"speed",speed,"sound",true,"reverse",reverse);
        f.clips().put(clip);
        return clip;
    }
    @Test public void reverseSplitMaintainsSourceTime()throws Exception{
        JSONObject original=movie(150,true);
        set(original,"z1",180);
        assertEquals(2000,ms(f));assertEquals(3099,source(original,0));
        assertThrows(IOException.class,()->split(f,0,10));
        split(f,0,1000);
        assertEquals(2000,ms(f));assertEquals(1000,start(f,1));
        assertEquals(1600,f.clips().getJSONObject(0).getInt("start"));
        assertEquals(1599,source(f.clips().getJSONObject(1),0));
        assertEquals(140,f.clips().getJSONObject(1).getInt("z0"));
        assertEquals(1,at(f,1000));assertEquals(0,at(f,999));
    }
    @Test public void splitLongSlowClipKeepsZoomInRange()throws Exception{
        JSONObject clip=movie(25,false);
        set(clip,"start",0);set(clip,"duration",7200000);set(clip,"end",7200000);
        set(clip,"z0",100);set(clip,"z1",300);
        split(f,0,14400000);
        assertEquals(200,f.clips().getJSONObject(0).getInt("z1"));
        assertEquals(200,f.clips().getJSONObject(1).getInt("z0"));
        assertEquals(28800000,ms(f));
        validate(f.doc);
    }
    @Test public void rampsAndTransitions()throws Exception{
        movie(100,false);movie(100,false);
        set(f.doc,"transition",2);
        ramp(f,0,new int[]{100,50,200});
        assertEquals(4,f.clips().length());
        assertEquals(0,join(f,1));assertEquals(0,join(f,2));assertEquals(2,join(f,3));
        assertEquals(3333,start(f,3));assertEquals(6333,ms(f));
        f.clips().getJSONObject(3).put("in",0);
        assertEquals(6500,ms(f));
        assertArrayEquals(new int[]{1280,720},size(f));
        set(f.doc,"ratio",1);set(f.doc,"quality",2);
        assertArrayEquals(new int[]{1080,1920},size(f));
    }
    @Test public void captionsRoundtripAtomicImportAndValidation()throws Exception{
        movie(100,false);
        String s="\ufeff1\r\n00:00:00,500 --> 00:00:01,800\r\nЛёд [0:v];\r\nвторая строка\r\n\r\n";
        String bad=s+"2\n00:00:01,700 --> 00:00:05,000\nВне видео";
        assertThrows(IOException.class,()->importSrt(f,new ByteArrayInputStream(bad.getBytes(StandardCharsets.UTF_8))));
        assertEquals(0,titles(f).length());
        assertEquals(1,importSrt(f,new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8))));
        String cmd=String.join(" ",MovieRender.build(f,new File(root,"safe.mp4"),root));
        assertFalse(cmd.contains("Лёд"));assertTrue(cmd.contains("overlay="));
        addTitle(f,title("Начало",0,400));File out=new File(root,"text.srt");
        writeSrt(f,out);
        String round=new String(Files.readAllBytes(out.toPath()),StandardCharsets.UTF_8);
        assertTrue(round.indexOf("Начало")<round.indexOf("Лёд"));
        f.doc.remove("titles");
        try(InputStream in=new FileInputStream(out)){assertEquals(2,importSrt(f,in));}
        JSONObject c=titles(f).getJSONObject(0);set(c,"style",99);
        assertThrows(IOException.class,()->validate(f.doc));
    }
    @Test public void onsetsAndAutomaticTrimming()throws Exception{
        byte[] bytes=new byte[8000*5*2];
        for(int t:new int[]{900,1900,3100})Arrays.fill(bytes,t*16,(t+20)*16,(byte)100);
        int[] hits=CutExtras.onsets(new ByteArrayInputStream(bytes));
        assertArrayEquals(new int[]{900,1900,3100},hits);
        movie(100,false);movie(200,true);movie(100,false);
        assertThrows(IOException.class,()->CutExtras.auto(f,1000,new int[0]));
        CutExtras.auto(f,1000,hits);
        assertEquals(3100,ms(f));assertEquals(1100,f.clips().getJSONObject(1).getInt("start"));
    }
    @Test public void historyAndArchiveOfStillSequence()throws Exception{
        CutExtras.sample(f);f.save("Пейзаж");
        assertEquals(6600,ms(f));assertEquals(2050,start(f,1));
        split(f,0,1150);f.save("Разрез");
        File archive=new File(root,"scenes.zip");f.archive(archive);
        try(InputStream in=new FileInputStream(archive)){
            Folio copy=Restore.unzip(root,in);
            assertEquals(4,copy.clips().length());assertEquals(3,titles(copy).length());
            copy.seek(1);assertEquals(3,copy.clips().length());
            assertTrue(copy.file(copy.clips().getJSONObject(0).getString("src")).isFile());
            copy.seek(2);assertEquals(4,copy.clips().length());
        }
    }
    @Test public void photoToTimelineAndMultiplePicker()throws Exception{
        try(ActivityController<Creative> holder=Robolectric.buildActivity(Creative.class).setup()){
            Creative a=holder.get();Folio p=Folio.create(a.root,PHOTO,"Снимок");
            Bitmap b=Bitmap.createBitmap(320,200,Bitmap.Config.ARGB_8888);b.eraseColor(0xff232323);
            File img=new File(root,"i.png");CanvasLab.save(b,img,false);b.recycle();
            CanvasLab.importPhoto(p,img,true);CutExtras.autoLight(p);
            assertTrue(p.layer().getInt("light")>0);
            set(p.layer(),"warm",55);p.save("Цвет");
            Bitmap result=CanvasLab.render(p,0);int px=result.getPixel(10,10);
            assertTrue(Color.red(px)>Color.blue(px));
            a.project=p;a.editor(result);a.photoMovie();idle(a);
            assertEquals(MOVIE,a.page);assertEquals(3000,ms(a.project));
            a.pick(Creative.STILLS);
            Intent pick=Shadows.shadowOf(a).getNextStartedActivity();assertTrue(pick.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE,false));
            Uri u=Uri.parse("content://test/a"),v=Uri.parse("content://test/b");
            byte[] data=Files.readAllBytes(img.toPath());
            for(Uri uri:new Uri[]{u,v})Shadows.shadowOf(a.getContentResolver()).registerInputStream(uri,new ByteArrayInputStream(data));
            ClipData clips=ClipData.newRawUri("Фото",u);clips.addItem(new ClipData.Item(v));
            Intent intent=new Intent();intent.setClipData(clips);
            a.onActivityResult(Creative.STILLS,android.app.Activity.RESULT_OK,intent);idle(a);
            assertEquals(3,a.project.clips().length());assertEquals(3000,a.cursor);
            a.history(a.project.position()-1);idle(a);assertEquals(1,a.project.clips().length());
            assertEquals(1,Folio.load(p.dir).position());
        }
    }
    @Test public void nativeTimeline()throws Exception{
        CutExtras.sample(f);f.save("Пример");
        try(ActivityController<Creative> holder=Robolectric.buildActivity(Creative.class).setup()){
            Creative a=holder.get();a.project=f;a.editor(null);
            CutPreview view=null;
            for(int i=0;i<a.body.getChildCount();i++)if(a.body.getChildAt(i) instanceof CutPreview)view=(CutPreview)a.body.getChildAt(i);
            assertNotNull(view);view.move(4100);assertEquals(2,view.selected);
            view.move(950);assertEquals(0,view.selected);
            view.load();
            long limit=System.nanoTime()+3_000_000_000L;
            while(view.image==null&&System.nanoTime()<limit){
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
                Thread.sleep(10);
            }
            assertNotNull(view.image);
            for(int w:new int[]{320,392,760}){
                int h=884;
                a.scroll.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
                a.scroll.layout(0,0,w,h);
                assertTrue(view.lanes.getWidth()<=w&&view.lanes.getWidth()>=w-48);
                Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);a.scroll.draw(new Canvas(b));
                if(System.getenv("SCREENSHOTS")!=null)CanvasLab.save(b,new File(System.getenv("SCREENSHOTS"),"movie-"+w+".png"),false);
                b.recycle();
            }
        }
    }
    @Test public void rejectOnlineAndMissingVoices(){
        android.speech.tts.Voice local=new android.speech.tts.Voice("a",Locale.forLanguageTag("ru"),150,100,false,Collections.emptySet());
        android.speech.tts.Voice absent=new android.speech.tts.Voice("b",Locale.forLanguageTag("ru"),300,100,false,Collections.singleton(android.speech.tts.TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED));
        android.speech.tts.Voice remote=new android.speech.tts.Voice("c",Locale.forLanguageTag("ru"),500,100,true,Collections.emptySet());
        Set<android.speech.tts.Voice> voices=new HashSet<>(Arrays.asList(absent,remote,local));
        assertSame(local,CutVoice.local(voices,"ru"));
        assertNull(CutVoice.local(voices,"en"));
        voices.remove(local);assertNull(CutVoice.local(voices,"ru"));
    }
    @Test public void fitTracksAndGuardRanges()throws Exception{
        movie(100,false);addTitle(f,title("A",500,3900));addTitle(f,title("B",3700,5100));
        set(f.doc,"audio","voice");set(f.doc,"audioAt",4500);
        MoviePanel.fitTracks(f);
        assertEquals(1,titles(f).length());
        assertEquals(3000,titles(f).getJSONObject(0).getInt("to"));assertEquals(2000,f.doc.getInt("audioAt"));
        set(f.doc,"rate",29.97);
        assertThrows(IOException.class,()->validate(f.doc));
    }
    @Test public void sharesOnlyTheSelectedCopy(){
        Uri item=Uri.parse("content://test/copy");
        for(String[] type:new String[][]{{"m4a","audio/mp4"},{"srt","application/x-subrip"},{"mp4","video/mp4"},{"jpg","image/jpeg"}}){
            Intent share=Creative.shareIntent(item,Creative.contentType(new File(root,"file."+type[0])));
            assertEquals(Intent.ACTION_SEND,share.getAction());assertEquals(type[1],share.getType());
            assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION,share.getFlags());
            assertEquals(1,share.getClipData().getItemCount());assertEquals(item,share.getClipData().getItemAt(0).getUri());
        }
    }
    @Test public void rollbackAndAnotherEdit()throws Exception{
        try(ActivityController<Creative> holder=Robolectric.buildActivity(Creative.class).setup()){
            Creative a=holder.get();CutExtras.sample(f);f.save("Начало");a.project=f;a.editor(null);
            View old=a.body;
            a.change("Ошибка",()->{set(f.doc,"quality",2);throw new IOException("Отмена");});
            idle(a);assertFalse(f.doc.has("quality"));assertNotSame(old,a.body);
            a.change("Формат",()->set(f.doc,"quality",0));idle(a);
            assertEquals(0,Folio.load(f.dir).doc.getInt("quality"));
        }
    }
    void fixture(File dir,JSONObject cases,String name,boolean audio)throws Exception{
        File sub=new File(dir,name+"-titles");sub.mkdirs();
        JSONArray args=new JSONArray(Arrays.asList(MovieRender.build(f,new File(dir,name),sub)));
        cases.put(name,obj("args",args,"duration",ms(f),"audio",audio,"width",size(f)[0],"height",size(f)[1],"rate",f.doc.optInt("rate",30)));
    }
    @Test public void renderFixtures()throws Exception{
        if(System.getenv("STUDIO_FIXTURES")==null)return;
        File dir=new File(System.getenv("STUDIO_FIXTURES"));dir.mkdirs();
        f=Folio.create(dir,MOVIE,"Пример");
        JSONObject cases=new JSONObject();
        CutExtras.sample(f);
        fixture(dir,cases,"landscape.mp4",false);
        set(f.doc,"quality",0);set(f.doc,"ratio",3);set(f.doc,"rate",50);
        set(f.doc,"pip",f.clips().getJSONObject(1).getString("src"));set(f.doc,"pipStill",true);
        set(f.doc,"pipLength",1200);set(f.doc,"pipAt",900);set(f.doc,"opacity",65);
        set(f.doc,"burn",false);
        CutExtras.auto(f,1000,null);
        fixture(dir,cases,"sticker.mp4",false);
        f=Folio.create(dir,MOVIE,"Монтаж");
        set(f.doc,"quality",0);set(f.doc,"ratio",1);set(f.doc,"rate",25);
        JSONObject c=movie(125,true);
        set(c,"fill",2);set(c,"effect",6);set(c,"turn",1);set(c,"steady",true);set(c,"inFade",450);
        set(c,"mirror",true);set(c,"light",12);set(c,"contrast",123);set(c,"z1",136);set(c,"panX",75);
        JSONObject b=movie(200,false);
        set(b,"effect",8);set(b,"in",1);set(b,"gain",20);set(b,"fill",1);
        JSONObject end=movie(400,false);
        set(end,"sound",false);set(end,"in",0);
        addTitle(f,title("Экспорт 44",450,2990));
        set(f.doc,"audio",f.asset("audio").getName());set(f.doc,"audioAt",220);set(f.doc,"audioTrim",190);set(f.doc,"musicFade",250);set(f.doc,"clean",true);
        set(f.doc,"pip",f.asset("mp4").getName());set(f.doc,"pipAt",370);set(f.doc,"pipLength",1600);
        set(f.doc,"pipSize",55);set(f.doc,"opacity",80);set(f.doc,"key",1);
        fixture(dir,cases,"portrait.mp4",true);fixture(dir,cases,"mix.m4a",true);
        f=Folio.create(dir,MOVIE,"Переходы");
        set(f.doc,"quality",0);set(f.doc,"rate",24);
        for(int i=0;i<Montage.FILTERS.length;i++){
            JSONObject v=movie(100,false);set(v,"sound",false);set(v,"end",860);set(v,"in",i%9);set(v,"effect",i);
        }
        fixture(dir,cases,"filters.mp4",false);
        f=Folio.create(dir,MOVIE,"Быстрый");
        set(f.doc,"quality",2);set(f.doc,"rate",60);set(f.doc,"ratio",2);
        set(movie(400,false),"end",1700);
        fixture(dir,cases,"square.mp4",true);
        f=Folio.create(dir,MOVIE,"Четверть");
        set(f.doc,"quality",0);set(f.doc,"ratio",4);set(movie(25,false),"end",650);
        fixture(dir,cases,"quarter.mp4",true);
        Files.write(new File(dir,"edit44.json").toPath(),cases.toString().getBytes(StandardCharsets.UTF_8));
    }
    @Test public void crOnlySrtAndInvalidUtf8()throws Exception{
        movie(100,false);
        String doc="1\r00:00:00,000 --> 00:00:01,000\rПривет\r\r2\r00:00:01,100 --> 00:00:02,000\rМир";
        assertEquals(2,importSrt(f,new java.io.ByteArrayInputStream(doc.getBytes("UTF-8"))));
        byte[] bad="1\n00:00:00,000 --> 00:00:01,000\nText".getBytes("UTF-8");
        bad[bad.length-1]=(byte)255;
        assertThrows(IOException.class,()->importSrt(f,new java.io.ByteArrayInputStream(bad)));
        assertEquals(2,titles(f).length());
    }
}
