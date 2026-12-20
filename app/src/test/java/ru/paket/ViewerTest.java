package ru.paket;

import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.zip.*;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ViewerTest {
    Context context=RuntimeEnvironment.getApplication();
    @Before public void setup(){RuntimeEnvironment.setQualifiers("w392dp-h800dp-port-mdpi");}
    void settle(ApkViewer viewer)throws Exception{
        for(int i=0;i<1800;i++){
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(40,TimeUnit.MILLISECONDS);
            if(!viewer.loading)return;
            Thread.sleep(10);
        }
        fail("Timeout");
    }
    View find(ApkViewer v,String tag){return v.getWindow().getDecorView().findViewWithTag(tag);}
    @Test public void chooseFileSearchAndReturn()throws Exception{
        Uri uri=Uri.parse("content://example/demo.apk");
        ByteArrayOutputStream stream=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(stream)){
            z.putNextEntry(new ZipEntry("AndroidManifest.xml"));z.write("<manifest package=\"org.demo\">\n<application/>\n</manifest>".getBytes("UTF-8"));z.closeEntry();
            z.putNextEntry(new ZipEntry("assets/message.txt"));z.write("Привет".getBytes("UTF-8"));z.closeEntry();
        }
        Shadows.shadowOf(context.getContentResolver()).registerInputStream(uri,new ByteArrayInputStream(stream.toByteArray()));
        File cache;
        try(ActivityController<ApkViewer> c=Robolectric.buildActivity(ApkViewer.class,new Intent().setData(uri)).setup()){
            ApkViewer v=c.get();settle(v);if(v.apk==null)fail(((TextView)find(v,"error")).getText().toString());cache=v.apk.source;
            assertTrue(cache.isFile());assertFalse(v.apk.compiledManifest());assertFalse(find(v,"dex").isEnabled());
            find(v,"manifest").performClick();settle(v);
            ((EditText)find(v,"search")).setText("ApPliCaTion");settle(v);
            assertEquals(1,((ListView)find(v,"list")).getCount());
            assertEquals(2,v.heading.getChildCount());
            View toolbarBack=v.heading.getChildAt(0);
            assertEquals("Назад",toolbarBack.getContentDescription());
            assertTrue(toolbarBack.performClick());settle(v);assertFalse(v.isFinishing());
            find(v,"resources").performClick();settle(v);
            ListView list=(ListView)find(v,"list");assertEquals(1,list.getCount());list.performItemClick(null,0,0);settle(v);
            assertTrue(((ListView)find(v,"list")).getItemAtPosition(0).toString().contains("Привет"));
            v.onBackPressed();settle(v);assertEquals(1,((ListView)find(v,"list")).getCount());
        }
        for(int i=0;i<80&&cache.exists();i++)Thread.sleep(10);
        assertFalse(cache.exists());
    }
    @Test public void editAndUndoCopy()throws Exception{
        String path=System.getenv("EDIT_SAMPLE");Assume.assumeTrue(path!=null);
        Uri uri=Uri.parse("content://example/project.apk");
        Shadows.shadowOf(context.getContentResolver()).registerInputStream(uri,new FileInputStream(path));
        try(ActivityController<ApkViewer> c=Robolectric.buildActivity(ApkViewer.class,new Intent().setData(uri)).setup()){
            ApkViewer v=c.get();settle(v);assertNotNull(find(v,"workshop"));
            ru.lab.LabTest.frame(v.findViewById(android.R.id.content),"workspace");
            find(v,"workshop").performClick();settle(v);
            ((EditText)find(v,"search")).setText("string/title  [default]");settle(v);
            ListView items=(ListView)find(v,"list");assertEquals(1,items.getCount());
            items.performItemClick(null,0,0);settle(v);
            EditText entry=(EditText)find(v,"edit");assertEquals("Same",entry.getText().toString());
            entry.setText("Атлас • Студия");
            ru.lab.LabTest.frame(v.findViewById(android.R.id.content),"edit-copy");
            find(v,"stage").performClick();settle(v);
            assertTrue(find(v,"build").isEnabled());
            ((EditText)find(v,"search")).setText("");settle(v);
            ru.lab.LabTest.frame(v.findViewById(android.R.id.content),"project");
            find(v,"changes").performClick();settle(v);
            ListView changed=(ListView)find(v,"list");assertEquals(1,changed.getCount());
            changed.performItemClick(null,0,0);settle(v);
            assertEquals("Атлас • Студия",((EditText)find(v,"edit")).getText().toString());
            find(v,"undo").performClick();settle(v);
            assertFalse(find(v,"build").isEnabled());
        }
    }
    @Test public void installedApkToSmali()throws Exception{
        String path=System.getenv("VIEWER_SAMPLE");Assume.assumeTrue(path!=null);
        PackageInfo info=new PackageInfo();info.packageName="ru.example.preview";
        info.applicationInfo=new ApplicationInfo();info.applicationInfo.packageName=info.packageName;info.applicationInfo.sourceDir=path;
        Shadows.shadowOf(context.getPackageManager()).installPackage(info);
        try(ActivityController<ApkViewer> c=Robolectric.buildActivity(ApkViewer.class,new Intent().putExtra("package",info.packageName)).setup()){
            ApkViewer v=c.get();settle(v);assertTrue(v.apk.dex.size()>=2);
            ru.lab.LabTest.frame(v.findViewById(android.R.id.content),"apk");
            find(v,"dex").performClick();settle(v);
            for(int i=0;i<v.apk.dex.size();i++){
                ((ListView)find(v,"list")).performItemClick(null,i,i);settle(v);
                ((EditText)find(v,"search")).setText("ru.paket.Main");settle(v);
                ListView result=(ListView)find(v,"list");
                if(result.getCount()==0){v.onBackPressed();settle(v);continue;}
                assertEquals("ru.paket.Main",result.getItemAtPosition(0));
                result.performItemClick(null,0,0);settle(v);
                assertTrue(((ListView)find(v,"list")).getCount()>8);
                ru.lab.LabTest.frame(v.findViewById(android.R.id.content),"smali");
                assertNull(find(v,"workshop"));assertNull(find(v,"editSource"));
                find(v,"java").performClick();settle(v);
                ListView source=(ListView)find(v,"list");assertNotNull(source);
                assertTrue(source.getCount()>8);
                ru.lab.LabTest.frame(v.findViewById(android.R.id.content),"jadx");
                ((EditText)find(v,"search")).setText("onCreate(");settle(v);assertTrue(source.getCount()>0);
                find(v,"exportJava").performClick();
                Intent document=Shadows.shadowOf(v).getNextStartedActivity();
                assertEquals(Intent.ACTION_CREATE_DOCUMENT,document.getAction());
                assertEquals("Main.java",document.getStringExtra(Intent.EXTRA_TITLE));
                Uri out=Uri.parse("content://example/code/unique.java");
                ByteArrayOutputStream dest=new ByteArrayOutputStream();
                Shadows.shadowOf(context.getContentResolver()).registerOutputStream(out,dest);
                Shadows.shadowOf(context.getContentResolver()).registerInputStream(out,new InputStream(){
                    InputStream actual;
                    public int read(){if(actual==null)actual=new ByteArrayInputStream(dest.toByteArray());try{return actual.read();}catch(IOException err){return -1;}}
                });
                v.onActivityResult(184,android.app.Activity.RESULT_OK,new Intent().setData(out));settle(v);
                assertTrue(dest.toString("UTF-8").contains("package ru.paket;"));
                assertTrue(dest.toString("UTF-8").contains("onCreate("));
                // D8 encodes the two layout flags as 1/0, never as object arrays.
                String javaText=dest.toString("UTF-8");
                for(String line:javaText.split("\n")){
                    if(line.contains("screenWidthDp")&&line.contains("fontScale")){
                        assertFalse("Invalid reference flag: "+line,line.contains("Object[]"));
                        assertFalse("Invalid null branch: "+line,line.contains("? 1 : null"));
                    }
                }
                find(v,"smali").performClick();settle(v);
                v.onBackPressed();settle(v);assertEquals("ru.paket.Main",((EditText)find(v,"search")).getText().toString());
                return;
            }
            fail("No class found");
        }finally{assertTrue(new File(path).isFile());}
    }
    private void tap(ApkViewer v,String name)throws Exception{
        View button=find(v,name);assertNotNull(name,button);
        assertTrue(name,button.isEnabled());button.performClick();settle(v);
    }
    private void select(ApkViewer v,int index)throws Exception{
        ((ListView)find(v,"list")).performItemClick(null,index,index);settle(v);
    }
    private void replace(ApkViewer v,String old,String fresh,String frame)throws Exception{
        EditText text=(EditText)find(v,"edit");assertNotNull(text);
        String source=text.getText().toString();assertTrue(old,source.contains(old));
        text.setText(source.replace(old,fresh));
        ru.lab.LabTest.frame(v.findViewById(android.R.id.content),frame);
        tap(v,"stage");
        if(find(v,"edit")!=null)fail("Stage failed "+text.getError());
        assertNotNull(find(v,"openProject"));
    }
    @Test public void stageThreeLanguages()throws Exception{
        String path=System.getenv("CODE_SAMPLE");Assume.assumeTrue(path!=null);
        Uri uri=Uri.parse("content://example/code.apk");
        Shadows.shadowOf(context.getContentResolver()).registerInputStream(uri,new FileInputStream(path));
        try(ActivityController<ApkViewer> c=Robolectric.buildActivity(ApkViewer.class,new Intent().setData(uri)).setup()){
            ApkViewer v=c.get();settle(v);
            tap(v,"manifest");tap(v,"editSource");
            EditText xml=(EditText)find(v,"edit");String original=xml.getText().toString();
            xml.setText("<manifest>");tap(v,"stage");assertNotNull(xml.getError());assertTrue(xml.isEnabled());
            xml.setText(original);assertNull(xml.getError());replace(v,"Demo","Новый заголовок","edit-manifest");
            v.onBackPressed();settle(v);tap(v,"dex");select(v,0);select(v,0);
            tap(v,"editSource");replace(v,"0x15","0x2a","edit-smali");
            v.onBackPressed();settle(v);select(v,2);tap(v,"java");tap(v,"editSource");
            replace(v,"First","Second","edit-java");
            tap(v,"editSource");assertTrue(((EditText)find(v,"edit")).getText().toString().contains("Second"));
            v.onBackPressed();settle(v);
            tap(v,"openProject");ru.lab.LabTest.frame(v.findViewById(android.R.id.content),"code-project");tap(v,"changes");assertEquals(3,((ListView)find(v,"list")).getCount());
            ru.lab.LabTest.frame(v.findViewById(android.R.id.content),"code-changes");
            select(v,2);tap(v,"undo");assertEquals(2,((ListView)find(v,"list")).getCount());
        }
    }
}
