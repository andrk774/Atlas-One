package ru.tools;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.Duration;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import static ru.tools.AtlasAi41Test.find;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w392dp-h850dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class KnowledgeUi43Test {
    private static void click(Knowledge a,String text)throws Exception{
        View button=find(a.list,text);assertNotNull(text,button);
        while(button!=null&&!button.isClickable())button=(View)button.getParent();
        assertNotNull(button);button.performClick();
        ready(a);
    }
    static void ready(Knowledge a)throws Exception{
        for(int n=0;n<500&&a.busy;n++){
            Thread.sleep(16);Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        }
        assertFalse(a.busy);
    }
    private static void picture(Knowledge a,String name,int width)throws Exception{
        View root=a.findViewById(android.R.id.content);
        int height=850;
        root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                     View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        root.layout(0,0,width,height);assertTrue(a.list.getWidth()>0);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
        if(System.getenv("SCREENSHOTS")==null)return;
        Bitmap b=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        try(OutputStream out=new FileOutputStream(new File(System.getenv("SCREENSHOTS"),"knowledge43-"+name+".png"))){
            root.draw(new Canvas(b));assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));
        }finally{b.recycle();}
    }

    @Test public void libraryCourseAndSearch()throws Exception{
        try(ActivityController<Knowledge> c=Robolectric.buildActivity(Knowledge.class).setup()){
            Knowledge a=c.get();ready(a);
            assertTrue((a.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
            picture(a,"home",392);
            click(a,"Обучение");picture(a,"courses",392);
            click(a,"Карты без интернета");picture(a,"lesson",392);
            click(a,"Включить GPS");assertEquals("Попробуйте ещё раз",a.status.getText().toString());
            click(a,"Открыть улицу без сети на нужном масштабе");
            a.back();click(a,"Карты без интернета");
            click(a,"−20°");click(a,"Четыре");assertNotNull(find(a.list,"Пройти ещё раз"));
            picture(a,"finished",392);a.home();click(a,"Библиотека");picture(a,"library",392);
            a.question="Карты";a.runSearch();ready(a);assertEquals(1,a.matched.size());
            picture(a,"answer",392);assertNotNull(find(a.list,"Подготовить ответ с источниками"));
            a.storage();picture(a,"storage",392);
        }
    }
    @Test public void sharingAndOfflinePages()throws Exception{
        try(ActivityController<Knowledge> c=Robolectric.buildActivity(Knowledge.class).setup()){
            Knowledge a=c.get();ready(a);
            a.wiki();picture(a,"wiki",392);a.maps();picture(a,"map",392);
            a.network();picture(a,"network",392);
            KnowledgeStore.Doc d=KnowledgeStore.Doc.text("note","Компас","Север","");
            a.preview(java.util.Collections.singletonList(d));click(a,"Компас");
            assertNotNull(find(a.list,"Север"));a.back();click(a,"Добавить в библиотеку");assertEquals(1,a.docs.size());
            a.medicine();picture(a,"health",392);click(a,"Вызов помощи");click(a,"Добавить в библиотеку");
            assertEquals(2,a.docs.size());a.catalog("wikipedia");picture(a,"catalog",392);
        }
    }
    @Test public void compactAndTablet()throws Exception{
        RuntimeEnvironment.getApplication().getSharedPreferences("atlas.one.launcher",0).edit().putString("theme","Светлая").apply();
        try(ActivityController<Knowledge> c=Robolectric.buildActivity(Knowledge.class).setup()){
            Knowledge a=c.get();ready(a);picture(a,"light",320);picture(a,"tablet",900);
            a.demo();ready(a);picture(a,"light-lesson",320);
        }
    }
    @Test @Config(sdk=26) @GraphicsMode(GraphicsMode.Mode.LEGACY) public void android8()throws Exception{
        try(ActivityController<Knowledge> c=Robolectric.buildActivity(Knowledge.class).setup()){
            Knowledge a=c.get();ready(a);click(a,"Обучение");
            click(a,"Карты без интернета");click(a,"Открыть улицу без сети на нужном масштабе");
            assertNotNull(find(a.list,"−20°"));
            a.home();click(a,"Карты");assertNotNull(find(a.list,"Открыть PMTiles"));
        }
    }
}
