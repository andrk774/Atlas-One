package ru.atlas.one;

import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.graphics.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
import static ru.atlas.one.JavaLibrary.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w390dp-h844dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class JavaCenterTest {
    Context c;
    @Before public void init(){c=RuntimeEnvironment.getApplication();}
    @Test public void searchAndManifest()throws Exception{
        assertTrue(QuickAction.JAVA.matches("jar эмулятор"));assertTrue(QuickAction.JAVA.matches("J2ME"));
        PackageManager pm=c.getPackageManager();
        assertFalse(pm.getActivityInfo(new ComponentName(c,JavaCenter.class),0).exported);
        ServiceInfo info=pm.getServiceInfo(new ComponentName(c,JavaSandbox.class),0);
        assertFalse(info.exported);
        assertTrue((info.flags&ServiceInfo.FLAG_ISOLATED_PROCESS)!=0);
        ProviderInfo provider=pm.resolveContentProvider("ru.atlas.one.javashare",0);
        assertFalse(provider.exported);assertTrue(provider.grantUriPermissions);
    }
    @Test public void selectLibraryAndEditor()throws Exception{
        try(var controller=Robolectric.buildActivity(JavaCenter.class).setup()){
            JavaCenter a=controller.get();View root=a.findViewById(android.R.id.content);
            OneTest.layout(root,390,844);
            OneTest.picture(root,390,844,"java-library");assertNotNull(OneTest.find(root,"Java-центр"));
            OneTest.find(root,"＋   Добавить JAR, JAD, CLASS или JAVA").performClick();
            Intent request=Shadows.shadowOf(a).getNextStartedActivity();
            assertEquals(Intent.ACTION_OPEN_DOCUMENT,request.getAction());
            OneTest.find(root,"〈 〉  Редактор Java").performClick();
            Intent launch=Shadows.shadowOf(a).getNextStartedActivity();
            assertTrue(launch.getBooleanExtra("editor",false));
            try(var next=Robolectric.buildActivity(JavaCenter.class,launch).setup()){
                JavaCenter edit=next.get();
                assertTrue(edit.editor.getText().toString().contains("main"));
                View v=edit.findViewById(android.R.id.content);
                OneTest.layout(v,390,844);OneTest.picture(v,390,844,"java-editor");
            }
        }
    }
    Info importDemo()throws Exception{
        try(InputStream in=c.getAssets().open("java-center/Orbit.jar")){return add(JavaShare.dir(c),"Orbit.jar",in,null);}
    }
    @Test public void isolatedSessionAndInput()throws Exception{
        Info info=importDemo();Profile p=new Profile();
        File f=JavaCenter.program(c,info.id);
        JavaSandbox svc=Robolectric.setupService(JavaSandbox.class);
        IBinder b=svc.onBind(null);
        JavaSandbox.Frame first=JavaSandbox.transact(b,"demo",f,info,p,0,false);
        assertTrue(first.active);assertTrue(first.draw.toString().contains("ОРБИТА    0"));
        JavaSandbox.Frame after=JavaSandbox.transact(b,"demo",null,info,p,-4,true);
        assertTrue(after.draw.toString().contains("ОРБИТА    1"));
        assertTrue(after.records.length>0);
        assertThrows(IOException.class,()->JavaSandbox.transact(b,"other",null,info,p,-4,true));
    }
    @Test public void detailOpensWithoutExecuting()throws Exception{
        Info info=importDemo();Intent show=new Intent(c,JavaCenter.class).putExtra("id",info.id);
        try(var controller=Robolectric.buildActivity(JavaCenter.class,show).setup()){
            JavaCenter a=controller.get();
            for(int i=0;i<100&&a.item==null;i++){Thread.sleep(15);OneTest.waitUi();}
            assertNotNull(a.status.getText().toString(),a.item);
            View root=a.findViewById(android.R.id.content);OneTest.layout(root,390,844);
            OneTest.picture(root,390,844,"java-card");
            assertNull(Shadows.shadowOf(a).getNextStartedActivity());
            OneTest.find(root,"▶   Запустить").performClick();
            Intent launch=Shadows.shadowOf(a).getNextStartedActivity();
            assertEquals(new ComponentName(c,JavaPlay.class),launch.getComponent());
        }
    }
    @Test public void gameSurfaceAndKeys()throws Exception{
        Info info=importDemo();Intent show=new Intent(c,JavaPlay.class).putExtra("id",info.id);
        JavaSandbox svc=Robolectric.setupService(JavaSandbox.class);
        Shadows.shadowOf((android.app.Application)c).setComponentNameAndServiceForBindService(
            new ComponentName(c,JavaSandbox.class),svc.onBind(null));
        try(var controller=Robolectric.buildActivity(JavaPlay.class,show).setup()){
            JavaPlay play=controller.get();View root=play.findViewById(android.R.id.content);
            for(int i=0;i<140&&OneTest.find(root,"→")==null;i++){Thread.sleep(15);OneTest.waitUi();}
            assertNotNull(play.status.getText().toString(),OneTest.find(root,"→"));
            OneTest.layout(root,390,844);OneTest.picture(root,390,844,"java-orbit");
            OneTest.find(root,"→").performClick();
            for(int i=0;i<100&&JavaCenter.profile(c,info.id).records.length==0;i++){Thread.sleep(15);OneTest.waitUi();}
            assertTrue(JavaCenter.profile(c,info.id).records.length>0);
        }
    }
    @Test public void privateShare()throws Exception{
        Info info=importDemo();
        JavaShare provider=Robolectric.setupContentProvider(JavaShare.class,"ru.atlas.one.javashare");
        android.net.Uri u=JavaShare.uri(info.id,"Orbit.jar");
        assertEquals("application/java-archive",provider.getType(u));
        assertThrows(FileNotFoundException.class,()->provider.openFile(u,"rw"));
        assertThrows(SecurityException.class,()->provider.getType(JavaShare.uri("../bad.jar","bad.jar")));
        assertThrows(SecurityException.class,()->provider.getType(JavaShare.uri(info.id+".bak","bad.jar")));
    }
    @Test public void swingSession()throws Exception{
        Info info;
        try(InputStream jar=getClass().getResourceAsStream("/java-center/Counter21.jar")){
            assertNotNull(jar);info=add(JavaShare.dir(c),"Counter21.jar",jar,null);
        }
        Intent show=new Intent(c,JavaPlay.class).putExtra("id",info.id);
        JavaSandbox svc=Robolectric.setupService(JavaSandbox.class);
        Shadows.shadowOf((android.app.Application)c).setComponentNameAndServiceForBindService(
            new ComponentName(c,JavaSandbox.class),svc.onBind(null));
        try(var controller=Robolectric.buildActivity(JavaPlay.class,show).setup()){
            JavaPlay play=controller.get();View root=play.findViewById(android.R.id.content);
            for(int i=0;i<120&&OneTest.find(root,"Прибавить")==null;i++){Thread.sleep(15);OneTest.waitUi();}
            View more=OneTest.find(root,"Прибавить");
            assertNotNull(play.status.getText().toString(),more);
            more.performClick();
            for(int i=0;i<120&&OneTest.find(root,"Прибавить")==more;i++){Thread.sleep(15);OneTest.waitUi();}
            assertNotNull(OneTest.find(root,"Сбросить"));assertNotSame(more,OneTest.find(root,"Прибавить"));
            OneTest.layout(root,390,844);OneTest.picture(root,390,844,"java-swing");
        }
    }
    @Test public void checkpointRoundTripAcrossIsolatedSessions()throws Exception{
        Info info=importDemo();Profile p=new Profile();
        File f=JavaCenter.program(c,info.id);
        JavaSandbox svc=Robolectric.setupService(JavaSandbox.class);IBinder b=svc.onBind(null);
        JavaSandbox.transact(b,"orbit",f,info,p,0,false);
        JavaSandbox.transact(b,"orbit",null,info,p,-4,true);
        JavaSandbox.transact(b,"orbit",null,info,p,-4,false);
        JavaSandbox.Frame state=JavaSandbox.event(b,"orbit",null,info,p,0,0,0,null,null);
        assertNotNull(state.checkpoint);
        JavaSandbox.Frame resumed=JavaSandbox.event(b,"other",f,info,p,0,0,0,null,state.checkpoint);
        assertEquals(state.draw,resumed.draw);assertArrayEquals(state.records,resumed.records);
        state.checkpoint[state.checkpoint.length-1]^=1;
        assertThrows(IOException.class,()->JavaSandbox.event(b,"another",f,info,p,0,0,0,null,state.checkpoint));
    }
}
