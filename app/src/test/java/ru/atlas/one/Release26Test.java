package ru.atlas.one;
import android.content.*;
import android.view.*;
import android.app.job.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Release26Test {
    @Test public void ruleConditions(){
        assertTrue(RulesPage.matches(0,false,false,0));
        assertFalse(RulesPage.matches(1,false,true,70));
        assertTrue(RulesPage.matches(2,false,true,10));
        assertTrue(RulesPage.matches(3,false,false,50));
        assertFalse(RulesPage.matches(3,true,true,-1));
        assertTrue(RulesPage.matches(4,true,true,0));
        assertFalse(RulesPage.matches(4,true,false,100));
        assertFalse(RulesPage.matches(42,true,true,50));
    }
    @Test public void localSettingsSnapshot()throws Exception{
        Context c=RuntimeEnvironment.getApplication();
        SharedPreferences p=c.getSharedPreferences("atlas.one.launcher",0);
        p.edit().putInt("accent",1).putBoolean("pin.MEDIA",true).putString("irrelevant","untouched").apply();
        RuleJob.perform(c,0,2);
        p.edit().putInt("accent",0).putInt("font",2).putBoolean("pin.MEDIA",false).putString("irrelevant","after").apply();
        RuleJob.restore(c);
        assertEquals(1,p.getInt("accent",-1));assertFalse(p.contains("font"));assertTrue(p.getBoolean("pin.MEDIA",false));
        assertEquals("after",p.getString("irrelevant",""));
        assertTrue(RuleJob.schedule(c,0,10000));
        assertEquals(1800000,c.getSystemService(JobScheduler.class).getPendingJob(RulesPage.BASE).getIntervalMillis());
    }
    @Test public void visualRules()throws Exception{
        RuntimeEnvironment.setQualifiers("w390dp-h844dp-port-mdpi");
        try(var c=Robolectric.buildActivity(RulesPage.class).setup()){
            RulesPage a=c.get();View root=a.findViewById(android.R.id.content);
            OneTest.layout(root,390,844);OneTest.waitUi();OneTest.picture(root,390,844,"rules");
            assertNotNull(OneTest.find(root,"Сохранить сценарий"));
            assertFalse(a.getPackageManager().getActivityInfo(a.getComponentName(),0).exported);
        }
    }
    @Test public void fileModes()throws Exception{
        for(String mode:new String[]{"versions","hash","sync"}){
            Intent i=new Intent(RuntimeEnvironment.getApplication(),DocumentsPage.class).putExtra("task",mode);
            try(var c=Robolectric.buildActivity(DocumentsPage.class,i).setup()){
                DocumentsPage a=c.get();
                View root=a.findViewById(android.R.id.content);OneTest.layout(root,390,790);OneTest.waitUi();OneTest.picture(root,390,790,mode);
                assertFalse(a.getPackageManager().getActivityInfo(a.getComponentName(),0).exported);
                assertTrue(a.page.getChildCount()>=3);
            }
        }
    }
    @Test public void digestAndCopy()throws Exception{
        byte[] b="abc".getBytes("UTF-8");ByteArrayOutputStream o=new ByteArrayOutputStream();
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",DocumentsPage.digest(new ByteArrayInputStream(b),o));
        assertArrayEquals(b,o.toByteArray());
        assertEquals("запись 2",DocumentsPage.valid("запись 2"));
        for(String name:new String[]{"","../file",".","..","a/b","a\\b","a\nb"})try{DocumentsPage.valid(name);fail();}catch(IOException expected){}
    }
    @Test public void difference(){
        Map<String,String> a=new HashMap<>(),b=new HashMap<>();
        a.put("same","1");b.putAll(a);a.put("changed","a");b.put("changed","b");a.put("missing","a");b.put("added","c");
        String diff=DocumentsPage.comparison(a,b);
        assertTrue(diff.contains("Совпадают 1"));assertTrue(diff.contains("различаются 1"));assertTrue(diff.contains("missing"));assertTrue(diff.contains("added"));
    }
    @Test public void shortcuts(){
        assertTrue(QuickAction.RULES.matches("сценариев автоматизация"));
        assertEquals(Section.DISK,QuickAction.HASH.owner());assertEquals(Section.BRIDGE,QuickAction.SYNC.owner());
        assertTrue(Section.MEDIA.matches("эквалайзер chromecast"));
    }
}
