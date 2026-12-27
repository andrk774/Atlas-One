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
public class StudioUi42Test {
    @Before public void bind(){
        android.app.Application app=RuntimeEnvironment.getApplication();
        StudioSandbox service=Robolectric.setupService(StudioSandbox.class);
        Shadows.shadowOf(app).setComponentNameAndServiceForBindService(
            new android.content.ComponentName(app,StudioSandbox.class),service.onBind(null));
    }
    private static void click(CodeStudio a,String text)throws Exception{
        View button=find(a.list,text);assertNotNull(text,button);
        while(button!=null&&!button.isClickable())button=(View)button.getParent();
        assertNotNull(button);button.performClick();
        for(int n=0;n<500&&a.busy;n++){
            Thread.sleep(16);Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        }
        assertFalse(a.busy);
    }
    private static void picture(CodeStudio a,String name,int width)throws Exception{
        View root=a.findViewById(android.R.id.content);
        int height=850;
        root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),
                     View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
        root.layout(0,0,width,height);assertTrue(a.list.getWidth()>0);
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(500));
        if(System.getenv("SCREENSHOTS")==null)return;
        Bitmap b=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        try(OutputStream out=new FileOutputStream(new File(System.getenv("SCREENSHOTS"),"studio42-"+name+".png"))){
            root.draw(new Canvas(b));assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));
        }finally{b.recycle();}
    }
    @Test public void demoFlow()throws Exception{
        try(ActivityController<CodeStudio> c=Robolectric.buildActivity(CodeStudio.class).setup()){
            CodeStudio a=c.get();assertTrue((a.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
            picture(a,"home",392);click(a,"Проверить и предложить правку");assertNotNull(a.pending);
            picture(a,"check",392);click(a,"Посмотреть изменения");picture(a,"proposal",392);
            click(a,"Применить к копии");assertTrue(a.home);
            click(a,"Проверить и предложить правку");assertTrue(a.check.startsWith("Пройдено 4 из 4"));picture(a,"success",392);
            a.back();click(a,"Изменения и журнал");picture(a,"log",392);
            assertEquals(1,a.project.changed());a.back();click(a,"Редактор и тесты");picture(a,"editor",392);
            a.back();click(a,"ИИ-агенты");picture(a,"team",392);
            a.back();click(a,"GitHub Actions");picture(a,"github",392);
            a.back();click(a,"Сравнение экранов");click(a,"Сравнить пиксели");
            assertEquals("Выберите оба снимка",a.status.getText().toString());
        }
    }
    @Test public void planAndTester()throws Exception{
        try(ActivityController<CodeStudio> c=Robolectric.buildActivity(CodeStudio.class).setup()){
            CodeStudio a=c.get();StudioProject p=a.project;
            StudioAgents.Job plan=new StudioAgents.Job(0,p.name,p.code(),p.goal);
            plan.run(q->"Найти ошибку\nПрогнать примеры");a.acceptJob(plan);
            assertEquals(2,a.steps.size());a.plan();picture(a,"plan",392);
            ((CheckBox)find(a.list,"Найти ошибку")).setChecked(true);
            a.back();assertEquals(1,a.completed.cardinality());
            StudioAgents.Job tests=new StudioAgents.Job(3,p.name,p.code(),p.goal);
            tests.run(q->"[[[3,5],8]]");a.acceptJob(tests);assertEquals("[[[3,5],8]]",a.suggested);
            a.agentResult();assertNotNull(find(a.list,"Проверить примеры ИИ"));
            tests.run(q->"[[[3,false],8]]");a.acceptJob(tests);assertTrue(a.suggested.isEmpty());
        }
    }
    @Test public void visualTolerance()throws Exception{
        Bitmap x=Bitmap.createBitmap(30,40,Bitmap.Config.ARGB_8888);
        x.eraseColor(Color.BLUE);Bitmap y=x.copy(Bitmap.Config.ARGB_8888,true);
        y.setPixel(0,0,Color.RED);y.setPixel(1,3,Color.rgb(1,0,255));
        assertEquals(2,StudioVisual.compare(x,y,0).different);
        assertEquals(1,StudioVisual.compare(x,y,8).different);
        assertEquals(0,StudioVisual.compare(x,x,8).different);
        assertThrows(AiNet.Problem.class,()->StudioVisual.compare(x,Bitmap.createBitmap(40,30,Bitmap.Config.ARGB_8888),0));
        ByteArrayOutputStream b=new ByteArrayOutputStream();x.compress(Bitmap.CompressFormat.PNG,100,b);
        assertEquals(30,StudioVisual.decode(new ByteArrayInputStream(b.toByteArray())).getWidth());
        assertThrows(AiNet.Problem.class,()->StudioVisual.decode(new ByteArrayInputStream(new byte[]{6})));
    }
    @Test public void compactAndTablet()throws Exception{
        RuntimeEnvironment.getApplication().getSharedPreferences("atlas.one.launcher",0).edit().putString("theme","Светлая").apply();
        try(ActivityController<CodeStudio> c=Robolectric.buildActivity(CodeStudio.class).setup()){
            CodeStudio a=c.get();picture(a,"light",320);picture(a,"tablet",900);
            click(a,"Редактор и тесты");picture(a,"light-editor",320);a.back();
            click(a,"ИИ-агенты");picture(a,"light-team",320);
        }
    }
    @Test @Config(sdk=26) @GraphicsMode(GraphicsMode.Mode.LEGACY) public void android8()throws Exception{
        try(ActivityController<CodeStudio> c=Robolectric.buildActivity(CodeStudio.class).setup()){
            CodeStudio a=c.get();
            click(a,"Проверить и предложить правку");assertNotNull(a.pending);
            a.back();click(a,"GitHub Actions");assertNotNull(find(a.list,"Запустить workflow"));
        }
    }
}
