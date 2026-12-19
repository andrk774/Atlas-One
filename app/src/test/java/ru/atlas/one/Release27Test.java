package ru.atlas.one;

import android.app.job.*;
import android.content.*;
import android.view.View;
import java.io.*;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.util.*;
import org.json.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Release27Test {
    private Context c;
    @Before public void setup(){c=RuntimeEnvironment.getApplication();}
    @Test public void importList()throws Exception{
        String h="12345678".repeat(8);
        assertEquals(h,ChecksumList.read(new ByteArrayInputStream(("\ufeff"+h+" *./notes/Мой файл.txt\r\n").getBytes("UTF-8"))).get("notes/Мой файл.txt"));
    }
    @Test public void refuseUntrustedPaths()throws Exception{
        String h="a".repeat(64)+"  ";
        for(String n:new String[]{"",".","..","../x","a/../../x","a//b","/x","a\\b","Z:/y","y\n"+h+"y"}){
            try{ChecksumList.read(new ByteArrayInputStream((h+n).getBytes()));fail(n);}catch(IOException expected){}
        }
    }
    @Test public void elseBranch()throws Exception{
        assertEquals("Пропуск • условие не выполнено",RuleJob.perform(c,99,0,0));
        assertTrue(RuleJob.perform(c,99,0,2).startsWith("Иначе · Снимков проверено"));
    }
    @Test public void persistentAndPausableSchedule(){
        c.getSharedPreferences("atlas.rules",0).edit().putInt("rule0",10000).apply();
        RuleJob.recover(c);RuleJob.recover(c);
        JobScheduler jobs=c.getSystemService(JobScheduler.class);
        assertTrue(jobs.getPendingJob(RulesPage.BASE).isPersisted());
        assertEquals(1,jobs.getAllPendingJobs().stream().filter(x->x.getId()==RulesPage.BASE).count());
        try{
            BackgroundPage.change(c,0,true);RuleJob.recover(c);
            assertNull(jobs.getPendingJob(RulesPage.BASE));
            BackgroundPage.change(c,0,false);
            assertNotNull(jobs.getPendingJob(RulesPage.BASE));
        }catch(IOException e){throw new AssertionError(e);}
    }
    @Test public void encryptedRestore()throws Exception{
        SharedPreferences home=c.getSharedPreferences(SettingsTransfer.HOME,0),rules=c.getSharedPreferences(SettingsTransfer.RULES,0);
        home.edit().putInt("columns",4).putString("token","private").apply();
        rules.edit().putInt("rule0",11000).putInt("else0",1).putString("log","private").apply();
        JSONObject export=SettingsTransfer.exportData(c,true,true);
        assertFalse(export.toString().contains("private"));
        char[] pass="проверка архива".toCharArray();
        byte[] zip=SettingsTransfer.crypt(true,export.toString().getBytes("UTF-8"),pass);
        home.edit().putInt("columns",1).apply();
        try{SettingsTransfer.crypt(false,zip,"неверный пароль".toCharArray());fail();}catch(GeneralSecurityException ok){}
        assertEquals(1,home.getInt("columns",0));
        byte[] opened=SettingsTransfer.crypt(false,zip,pass);
        SettingsTransfer.apply(c,new JSONObject(new String(opened,"UTF-8")),true,true);
        assertEquals(4,home.getInt("columns",0));assertEquals(1,rules.getInt("else0",0));
        zip[zip.length-1]^=2;
        try{SettingsTransfer.crypt(false,zip,pass);fail();}catch(GeneralSecurityException ok){}
    }
    @Test public void malformedArchiveMakesNoChanges()throws Exception{
        JSONObject malformed=new JSONObject().put(SettingsTransfer.HOME,new JSONObject().put("accent",1))
            .put(SettingsTransfer.RULES,new JSONObject().put("rule2",46000));
        try{SettingsTransfer.apply(c,malformed,true,true);fail();}catch(IOException ok){}
        assertFalse(c.getSharedPreferences(SettingsTransfer.HOME,0).contains("accent"));
        assertFalse(SettingsTransfer.valid("else2",4,false));
        assertFalse(SettingsTransfer.valid("order","FILES,FILES",true));
        assertTrue(SettingsTransfer.valid("order","FILES,MEDIA",true));
    }
    @Test public void versionsRespectOptIn()throws Exception{
        File f=new File(c.getCacheDir(),"notes");Files.write(f.toPath(),new byte[]{9,8});
        File versions=new File(c.getNoBackupFilesDir(),"snapshots");
        AutoVersions.beforeTrash(c,f);assertFalse(versions.exists());
        c.getSharedPreferences(AutoVersions.PREF,0).edit().putInt("limit",1).apply();
        AutoVersions.beforeTrash(c,f);
        assertEquals(2,versions.listFiles().length);
        Files.write(f.toPath(),new byte[1048577]);
        try{AutoVersions.beforeTrash(c,f);fail();}catch(IOException expected){}
        assertEquals(1048577,f.length());assertEquals(2,versions.listFiles().length);
    }
    @Test public void wifiMissingTimeNeverCountsAsAnOutage()throws Exception{
        JSONArray events=new JSONArray("[{at:20000,gap:true},{at:12000,lost:true},{at:8000},{at:3000,lost:true,duration:5000}]");
        String result=WifiJournal.summary(events,0);
        assertTrue(result.contains("подтверждено 5 с"));
        assertTrue(result.contains("Без данных о длительности · 1"));
        assertTrue(WifiJournal.summary(events,14000).contains("Обрывов · 0"));
    }
    @Test public void newScreens()throws Exception{
        for(Class<? extends SheetPage> screen:Arrays.asList(BackgroundPage.class,SettingsTransfer.class,RulesPage.class)){
            try(var activity=Robolectric.buildActivity(screen).setup()){
                View root=activity.get().getWindow().getDecorView();
                OneTest.layout(root,720,1340);
                OneTest.picture(root,720,1340,screen.getSimpleName());
                OneTest.layout(root,320,510);
                assertEquals(320,root.getWidth());assertTrue(activity.get().page.getChildCount()>=3);
            }
        }
    }
}
