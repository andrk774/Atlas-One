package ru.lab;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.os.*;
import android.content.*;
import android.app.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LabTest {
    public static void frame(View view,String name)throws Exception{
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(120,TimeUnit.MILLISECONDS);
        int w=392,h=800;
        view.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        view.layout(0,0,w,h);
        // A scene computes projected coordinates during draw, even in headless CI.
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        try{
            view.draw(new Canvas(b));
            String dir=System.getenv("SCREENSHOTS");
            if(dir==null)return;
            try(OutputStream out=new FileOutputStream(new File(dir,name+".png"))){
                assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));
            }
        }finally{b.recycle();}
    }
    @Test public void compareAndDigest()throws Exception{
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",LocalTools.hash("abc"));
        String v=LocalTools.diff("a\nc","a\nb\nc");assertTrue(v.contains("+ 2  b"));assertFalse(v.contains("− 2"));
        assertTrue(LocalTools.diff("a\nb\nc","a\nc").contains("− 2  b"));
        assertTrue(LocalTools.diff("x\r\n","x\n").contains("␍"));
        assertThrows(IOException.class,()->LocalTools.utf8(new byte[]{(byte)0xff}));
    }
    @Test public void profile()throws Exception{
        LocalTools.Profile p=new LocalTools.Profile();
        p.read("<Project><PropertyGroup><PublishAot>true</PublishAot><SelfContained>false</SelfContained></PropertyGroup></Project>");
        p.read("<Project xmlns='http://schemas.microsoft.com/developer/msbuild/2003'><PropertyGroup><RuntimeIdentifier>linux-x64</RuntimeIdentifier><PublishAot Condition='x'>false</PublishAot></PropertyGroup></Project>");
        assertTrue(p.yes("publishaot"));assertTrue(p.summary().contains("linux-x64"));assertTrue(p.summary().contains("автономная"));
        assertThrows(IOException.class,()->p.read("<!DOCTYPE Project><Project/>"));
        assertThrows(Exception.class,()->p.read("<other/>"));
        assertThrows(Exception.class,()->p.read("<Project>"));
    }
    @Test public void desktopReport()throws Exception{
        assertTrue(Diagnostics.report("{\"schema\":\"atlas.diagnostics.1\",\"checks\":{\"PyTorch\":{\"state\":\"not_found\"}}}").contains("Не найдено"));
        assertTrue(Diagnostics.report("{\"schema\":\"atlas.inventory.1\",\"files\":[],\"types\":{\"Mesh\":2}}").contains("Mesh"));
        assertThrows(IOException.class,()->Diagnostics.report("{\"schema\":\"bad\"}"));
    }
    @Test public void editAndBack()throws Exception{
        RuntimeEnvironment.setQualifiers("w392dp-h800dp-port-mdpi");
        try(org.robolectric.android.controller.ActivityController<LabActivity> c=Robolectric.buildActivity(LabActivity.class).setup()){
            LabActivity a=c.get();frame(a.root,"lab");
            assertTrue((a.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
            a.editExample("example.py");frame(a.root,"editor");
            String code=a.text();assertTrue(code.contains("estimate"));
            a.result("SHA-256",LocalTools.hash(code),null);a.onBackPressed();assertEquals(code,a.text());
            a.pick(LabActivity.COMPARE);
            Intent picker=Shadows.shadowOf(a).getNextStartedActivity();assertTrue(picker.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY,false));
            a.onBackPressed();a.editExample("example.csproj");a.inspectXml(null);
            for(int i=0;i<150&&a.mode.equals("edit");i++){Thread.sleep(12);Shadows.shadowOf(Looper.getMainLooper()).idle();}
            assertEquals("report",a.mode);frame(a.root,"aot");
        }
    }
    @Test public void syntaxBinder()throws Exception{
        RuntimeEnvironment.setQualifiers("w392dp-h800dp-port-mdpi");
        try(org.robolectric.android.controller.ActivityController<LabActivity> c=Robolectric.buildActivity(LabActivity.class).setup()){
            LabActivity a=c.get();a.editExample("example.py");
            ParseService service=Robolectric.buildService(ParseService.class).create().get();
            Diagram diagram=ParseService.analyze(service.onBind(new Intent()),a.asset("example.py"));
            assertTrue(diagram.dot,diagram.dot.contains("\"remaining\" -> \"estimate\""));
            assertTrue(diagram.text.contains("if speed"));a.diagram(diagram);frame(a.root,"python");
            byte[] other="class Класс:\n def first(self):\n  return self.second()\n def second(self):\n  return 'example()' # ignored()\n".getBytes(StandardCharsets.UTF_8);
            Diagram nested=new Diagram(other,PyTree.parse(other));
            assertTrue(nested.dot,nested.dot.contains("Класс.second"));assertFalse(nested.dot.contains("ignored"));assertFalse(nested.dot.contains("example"));
            assertEquals(1,PyTree.parse("def x(:".getBytes(StandardCharsets.UTF_8))[1]);
            assertThrows(IllegalArgumentException.class,()->ParseService.analyze(null,new byte[524289]));
        }
    }
    @Test public void editsSurviveFailedWriteAndOldThread()throws Exception{
        try(org.robolectric.android.controller.ActivityController<LabActivity> c=Robolectric.buildActivity(LabActivity.class).setup()){
            LabActivity a=c.get();a.editExample("example.py");
            String old=a.original;a.editor.setText("new lines");a.savedText=a.text();a.output=a.savedText.getBytes("UTF-8");
            a.onActivityResult(LabActivity.SAVE,Activity.RESULT_OK,new Intent().setData(android.net.Uri.parse("content://missing.invalid/forbidden")));
            for(int i=0;i<150&&!a.editor.isEnabled();i++){Thread.sleep(10);Shadows.shadowOf(Looper.getMainLooper()).idle();}
            assertTrue(a.editor.isEnabled());assertEquals(old,a.original);assertEquals("new lines",a.text());assertFalse(a.done(new Thread()));
        }
    }
    @Test public void distinctConfigValues()throws Exception{
        LocalTools.Profile profile=new LocalTools.Profile();
        profile.read("<Project><PropertyGroup Condition=\"'$(Configuration)'=='Release'\"><PublishAot>true</PublishAot></PropertyGroup>"+
            "<PropertyGroup Condition=\"'$(Configuration)'=='Debug'\"><PublishAot>false</PublishAot></PropertyGroup></Project>");
        assertEquals("true",profile.byConfig.get("release").get("publishaot"));
        assertEquals("false",profile.byConfig.get("debug").get("publishaot"));
    }
}
