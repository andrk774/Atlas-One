package ru.atlas.one;

import android.content.*;
import java.io.*;
import java.nio.file.Files;
import java.util.Map;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class Rules33Test {
    private final Context c=RuntimeEnvironment.getApplication();
    private final SharedPreferences db=c.getSharedPreferences(SettingsTransfer.RULES,0);
    private final RuleSignal yes=new RuleSignal(51,true,true,null,null);
    private RuleFile group(boolean any)throws Exception{
        return new RuleFile(1000,2,"Дома","12012012012",true,"29",any);
    }
    @Test public void transferPreservesAllStepsAndDisabledState()throws Exception{
        RuleFile file=RuleFile.read(new ByteArrayInputStream(group(true).json().getBytes("UTF-8")));
        assertThrows(IOException.class,()->RuleFile.read(new ByteArrayInputStream(new byte[RuleFile.LIMIT+1])));
        assertEquals(0,file.add(db));
        assertFalse(db.contains("rule0"));
        JSONObject backup=SettingsTransfer.exportData(c,false,true);
        db.edit().clear().commit();SettingsTransfer.apply(c,backup,false,true);
        assertTrue(db.contains("draft0"));assertFalse(db.contains("rule0"));
        assertEquals(file.json(),RuleFile.load(db,0).json());
        assertEquals(1000,RuleFile.read("{\"format\":\"AtlasRule1\",\"code\":1000,\"else\":2}").code);
        assertEquals(7,RuleFile.read("{\"format\":\"AtlasRule2\",\"code\":1070000,\"else\":0}").when);
        for(JSONObject bad:new JSONObject[]{new JSONObject(file.json()).put("tail","0".repeat(12)),
                new JSONObject(file.json()).put("extra","0"),new JSONObject(file.json()).put("resume","true"),
                new JSONObject(file.json()).put("url","x")})
            assertThrows(IOException.class,()->RuleFile.read(bad.toString()));
    }
    @Test public void restorePreviewShowsChangedKeysWithoutValues()throws Exception{
        SharedPreferences home=c.getSharedPreferences(SettingsTransfer.HOME,0);
        home.edit().putString("folder.FILES","До").putInt("columns",2).putBoolean("pin.MEDIA",true).apply();
        db.edit().putString("name0","Только для меня").putInt("rule0",1000).apply();
        JSONObject data=new JSONObject()
            .put(SettingsTransfer.HOME,new JSONObject().put("folder.FILES","После").put("columns",2).put("hide.MEDIA",true))
            .put(SettingsTransfer.RULES,new JSONObject().put("name0","Новое имя").put("rule0",1000));
        Map<String,?> beforeHome=home.getAll(),beforeRules=db.getAll();
        String preview=SettingsTransfer.preview(c,data,true,false);
        for(String key:new String[]{"folder.FILES","hide.MEDIA","pin.MEDIA","пропущено"})
            assertTrue(preview,preview.contains(key));
        assertFalse(preview.contains("name0"));
        preview=SettingsTransfer.preview(c,data,true,true);
        assertTrue(preview,preview.contains("name0"));
        for(String value:new String[]{"После","Только для меня","Новое имя"})assertFalse(preview.contains(value));
        assertEquals(beforeHome,home.getAll());assertEquals(beforeRules,db.getAll());
        data.getJSONObject(SettingsTransfer.RULES).put("extra0","11");
        assertThrows(IOException.class,()->SettingsTransfer.preview(c,data,true,true));
        assertThrows(IOException.class,()->SettingsTransfer.apply(c,data,true,true));
        assertEquals(beforeHome,home.getAll());assertEquals(beforeRules,db.getAll());
    }
    @Test public void changedValueInvalidatesAnOtherwiseIdenticalPreview()throws Exception{
        db.edit().putString("name0","До").putInt("rule0",1000).apply();
        JSONObject source=new JSONObject().put(SettingsTransfer.RULES,new JSONObject().put("rule0",1000).put("name0","После"));
        JSONObject before=SettingsTransfer.exportData(c,false,true);
        String preview=SettingsTransfer.preview(c,source,false,true);
        db.edit().putString("name0","В процессе").apply();
        assertEquals(preview,SettingsTransfer.preview(c,source,false,true));
        assertThrows(IOException.class,()->SettingsTransfer.applyIfUnchanged(c,before,source,false,true));
        assertEquals("В процессе",db.getString("name0",""));
        db.edit().putString("name0","До").putString("log","Фоновая запись").apply();
        SettingsTransfer.applyIfUnchanged(c,before,source,false,true);
        assertEquals("После",db.getString("name0",""));
        assertEquals("Фоновая запись",db.getString("log",""));
    }
    @Test public void groupsAndDebugReadOnly()throws Exception{
        RuleFile all=group(false),any=group(true);
        RuleSignal unknown=new RuleSignal(90,true,null,null,null),no=new RuleSignal(50,false,false,null,null);
        assertEquals(Boolean.TRUE,all.matches(yes));
        assertEquals(Boolean.FALSE,all.matches(new RuleSignal(50,true,true,null,null)));
        assertNull(all.matches(unknown));assertEquals(Boolean.FALSE,any.matches(no));
        assertEquals(Boolean.TRUE,any.matches(unknown));
        assertNull(any.matches(new RuleSignal(50,false,null,null,null)));
        assertEquals(Boolean.FALSE,all.matches(new RuleSignal(-1,false,null,null,null)));
        Map<String,?> before=db.getAll();
        String trace=Sequences.debug(all,yes,yes,true);
        assertTrue(trace,trace.contains("51%")&&trace.contains("Тогда")&&trace.contains("12. "));
        assertTrue(Sequences.debug(all,yes,no,true).contains("Иначе"));
        assertTrue(Sequences.debug(all,yes,unknown,true).contains("нет данных"));
        assertEquals(before,db.getAll());
    }
    @Test public void uncertainWifiResetsBaseline()throws Exception{
        assertNull(RuleSignal.wifi(null));
        assertNull(RuleSignal.transport(true,true,false));
        assertNull(RuleSignal.transport(false,true,true));
        assertNull(RuleSignal.transport(false,false,false));
        assertEquals(Boolean.TRUE,RuleSignal.transport(false,true,false));
        assertEquals(Boolean.FALSE,RuleSignal.transport(false,false,true));
        RuleFile leave=new RuleFile(RuleFile.encode(RuleFile.LEAVE,0,0,0,0),0);
        RuleSignal unknown=new RuleSignal(55,true,null,null,null),off=new RuleSignal(55,true,false,null,null);
        assertNull(unknown.condition(8));assertNull(unknown.active(leave));
        int n=0;
        for(RuleSignal sample:new RuleSignal[]{yes,unknown,off,yes,off}){
            SharedPreferences.Editor edit=db.edit();
            assertEquals(n==4,RuleJob.record(leave,0,db,edit,0,sample,n==0));edit.apply();n++;
        }
    }
    @Test public void snapshotsDistinguishEmptyUnreadableAndFailurePolicy()throws Exception{
        File base=new File(c.getNoBackupFilesDir(),"snapshots");
        Files.createDirectories(base.toPath());
        assertEquals(RuleResult.Status.SKIPPED,RuleJob.snapshots(base).status);
        File invalid=new File(base,"bad.json");Files.write(invalid.toPath(),new byte[0]);
        assertEquals(RuleResult.Status.ERROR,RuleJob.snapshots(invalid).status);
        for(boolean resume:new boolean[]{false,true}){
            RuleFile rule=new RuleFile(100,0,"Снимки","2",resume,"",false);
            assertEquals(RuleResult.Status.ERROR,RuleJob.execute(c,rule,yes).status);
            assertEquals(resume,db.contains("desktop"));
        }
    }
    @Test public void visibilityCheckedOnEveryRun()throws Exception{
        RuleFile open=new RuleFile(300,0);
        SharedPreferences home=c.getSharedPreferences(SettingsTransfer.HOME,0);
        home.edit().putBoolean("hide.FILES",true).apply();
        RuleResult hidden=RuleJob.execute(c,open,yes);
        assertNull(hidden.open);assertEquals(RuleResult.Status.SKIPPED,hidden.status);
        assertTrue(hidden.message.contains("скрыт"));
        home.edit().remove("hide.FILES").apply();
        assertEquals(Section.FILES,RuleJob.execute(c,open,yes).open);
    }
    @Test public void cancellationAndAlternateCannotRunTheChain()throws Exception{
        RuleFile rule=new RuleFile(1000,1,"Тест","22",true,"",false);
        RuleSignal no=new RuleSignal(5,false,false,null,null);
        assertEquals(RuleResult.Status.SUCCESS,RuleJob.execute(c,rule,no).status);
        assertFalse(db.contains("desktop"));
        RuleSignal unknown=new RuleSignal(5,false,null,null,null);
        assertEquals(RuleResult.Status.SKIPPED,RuleJob.execute(c,rule,unknown).status);
        assertFalse(db.contains("desktop"));
        Thread.currentThread().interrupt();
        RuleResult cancelled;
        try{cancelled=RuleJob.execute(c,rule,yes);}
        finally{Thread.interrupted();}
        assertEquals(RuleResult.Status.CANCELLED,cancelled.status);
        assertNull(cancelled.open);assertFalse(db.contains("desktop"));
    }
    @Test public void importKeepsUnsavedSlotsFreeOfPersistentState()throws Exception{
        assertEquals(2,group(false).add(db,new java.util.HashSet<>(java.util.Arrays.asList(0,1))));
        assertFalse(db.contains("draft0"));assertFalse(db.contains("draft1"));
        assertTrue(db.contains("draft2"));
    }
    @Test public void editingIsLocalAcrossSwitchAndRecreation()throws Exception{
        db.edit().putInt("rule0",1000).putInt("else0",2).putString("tail0","21").putBoolean("resume0",true).apply();
        Map<String,?> original=db.getAll();
        try(var controller=Robolectric.buildActivity(RulesPage.class).setup()){
            RulesPage page=controller.get();
            page.editSequence("Дом","01",false);
            page.swapBranches();
            org.robolectric.shadows.ShadowDialog.getLatestDialog().dismiss();
            assertEquals("01",page.current().tail);assertEquals(0,page.current().task);
            assertEquals(2,page.current().alternate);
            page.load(1);controller.recreate();page=controller.get();page.load(0);
            assertEquals("01",page.current().tail);assertEquals(original,db.getAll());
            page.discard();assertEquals("21",page.current().tail);assertTrue(page.current().resume);
            assertEquals(original,db.getAll());
            page.editSequence("Дом","01",false);page.save();
            assertEquals("01",db.getString("tail0",""));assertFalse(db.getBoolean("resume0",true));
        }
    }
}
