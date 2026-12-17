package ru.atlas;

import android.app.*;
import android.app.job.JobScheduler;
import android.content.*;
import android.content.pm.*;
import android.os.Build;
import java.io.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class IntegrationTest {
    @Test public void contentProviders(){
        assertEquals(35,Build.VERSION.SDK_INT);
        PackageManager pm=RuntimeEnvironment.getApplication().getPackageManager();
        for(String name:new String[]{"files","video","assets"}){
            ProviderInfo p=pm.resolveContentProvider("ru.atlas.one."+name,0);
            assertNotNull(p);assertEquals("ru.atlas.one",p.packageName);
            assertFalse(p.exported);assertTrue(p.grantUriPermissions);
        }
    }
    @Test public void unityCacheFilesOpenPrivateTextureViewer()throws Exception{
        org.robolectric.shadows.ShadowEnvironment.addExternalDir("primary");
        try(org.robolectric.android.controller.ActivityController<FilesActivity> c=Robolectric.buildActivity(FilesActivity.class).setup()){
            FilesActivity a=c.get();
            for(String name:new String[]{"__data","textures.bundle","materials.assets"}){
                File file=new File(a.getFilesDir(),name);
                a.openByName(file);
                Intent i=Shadows.shadowOf(a).getNextStartedActivity();
                assertEquals("ru.unity.TextureActivity",i.getComponent().getClassName());
                assertFalse(a.getPackageManager().getActivityInfo(i.getComponent(),0).exported);
                assertEquals(file.getAbsolutePath(),i.getStringExtra("file"));
            }
        }
    }
    @Test public void fileToBridgeAndInstaller()throws Exception{
        org.robolectric.shadows.ShadowEnvironment.addExternalDir("primary");
        try(org.robolectric.android.controller.ActivityController<FilesActivity> c=Robolectric.buildActivity(FilesActivity.class).setup()){
            FilesActivity activity=c.get();
            File local=new File(activity.getFilesDir(),"local");local.mkdirs();
            File doc=new File(local,"sample.apks");
            try(OutputStream os=new FileOutputStream(doc)){os.write(42);}
            for(boolean install:new boolean[]{false,true}){
                Plus.send(activity,Collections.singletonList(doc),install);
                Intent intent=Shadows.shadowOf(activity).getNextStartedActivity();
                assertEquals("ru.atlas.one",intent.getComponent().getPackageName());
                assertEquals(install?"ru.paket.Main":"ru.most.Main",intent.getComponent().getClassName());
                assertEquals("ru.atlas.one.files",intent.getData().getAuthority());
                assertEquals(intent.getData(),intent.getClipData().getItemAt(0).getUri());
                try(InputStream in=activity.getContentResolver().openInputStream(intent.getData())){
                    assertEquals(42,in.read());
                }
            }
        }
    }
    private void toggle(Activity app,boolean net)throws Exception{
        Class<?> reminder=Class.forName(app.getClass().getPackage().getName()+".Reminder");
        java.lang.reflect.Method method=reminder.getDeclaredMethod("schedule",app.getClass().getSuperclass(),boolean.class);
        method.setAccessible(true);method.invoke(null,app,net);
    }
    @Test public void remindersDoNotCancelOneAnother()throws Exception{
        try(org.robolectric.android.controller.ActivityController<ru.fraza.Main> a=Robolectric.buildActivity(ru.fraza.Main.class).setup();
            org.robolectric.android.controller.ActivityController<ru.reliz.Main> b=Robolectric.buildActivity(ru.reliz.Main.class).setup()){
            JobScheduler jobs=a.get().getSystemService(JobScheduler.class);
            toggle(a.get(),false);toggle(b.get(),true);
            assertEquals("ru.fraza.Reminder",jobs.getPendingJob(711).getService().getClassName());
            assertEquals("ru.reliz.Reminder",jobs.getPendingJob(712).getService().getClassName());
            toggle(a.get(),false);
            assertNull(jobs.getPendingJob(711));assertNotNull(jobs.getPendingJob(712));
        }
    }
}
