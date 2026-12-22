package ru.atlas.one;

import android.content.*;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class Repair321Test {
    final Context c=RuntimeEnvironment.getApplication();
    final SharedPreferences desktop=c.getSharedPreferences(SettingsTransfer.HOME,0);
    final SharedPreferences db=c.getSharedPreferences(SettingsTransfer.RULES,0);

    @Test public void existingProfileCannotHideEverything() throws Exception {
        JSONObject all=new JSONObject();
        for(Section s:Section.values())all.put("hide."+s.name(),true);
        desktop.edit().putString("layout.1",all.toString()).putInt("columns",4).commit();
        assertFalse(LayoutProfiles.restore(desktop,1));
        assertEquals(4,desktop.getInt("columns",0));
        assertEquals(0,desktop.getInt("layout.active",0));
    }
    @Test public void existingProfileCannotOverwriteControlKeys() throws Exception {
        desktop.edit().putString("layout.1","{\"layout.lock\":true}").commit();
        assertFalse(LayoutProfiles.restore(desktop,1));
        assertFalse(LayoutProfiles.locked(desktop));
    }
    @Test public void existingDraftStopsOldSchedule() throws Exception {
        android.app.job.JobScheduler jobs=c.getSystemService(android.app.job.JobScheduler.class);
        db.edit().putInt("rule0",10000).commit();
        RuleJob.recover(c);
        assertNotNull(jobs.getPendingJob(RulesPage.BASE));
        db.edit().putInt("draft0",0).commit();
        RuleJob.recover(c);
        assertNull(jobs.getPendingJob(RulesPage.BASE));
        assertTrue(db.contains("draft0"));
    }
    @Test public void invalidArchiveCannotEnableDraft() throws Exception {
        desktop.edit().putInt("columns",3).commit();
        db.edit().putInt("rule0",0).commit();
        JSONObject archive=new JSONObject().put(SettingsTransfer.HOME,new JSONObject().put("columns",2))
            .put(SettingsTransfer.RULES,new JSONObject().put("draft1",0).put("rule1",10000));
        assertThrows(java.io.IOException.class,()->SettingsTransfer.apply(c,archive,true,true));
        assertEquals(3,desktop.getInt("columns",0));
        assertTrue(db.contains("rule0"));assertFalse(db.contains("rule1"));
    }
    @Test public void cannotImportHiddenDesktop() throws Exception {
        JSONObject all=new JSONObject();
        for(Section s:Section.values())all.put("hide."+s.name(),true);
        JSONObject archive=new JSONObject().put(SettingsTransfer.HOME,all);
        assertThrows(java.io.IOException.class,()->SettingsTransfer.apply(c,archive,true,false));
        assertFalse(SettingsTransfer.valid("layout.1",all.toString(),true));
    }
    @Test public void incompatibleSnapshotCannotPoisonDesktop() throws Exception {
        desktop.edit().putInt("columns",3).commit();
        db.edit().putString("desktop","{\"columns\":\"four\"}").commit();
        assertThrows(java.io.IOException.class,()->RuleJob.restore(c));
        assertEquals(3,desktop.getInt("columns",0));
    }
    @Test public void snapshotRespectsLayoutLock() throws Exception {
        desktop.edit().putBoolean("layout.lock",true).putInt("columns",3).commit();
        db.edit().putString("desktop","{\"columns\":2}").commit();
        assertThrows(java.io.IOException.class,()->RuleJob.restore(c));
        assertEquals(3,desktop.getInt("columns",0));
    }
    @Test public void importedRuleDoesNotInheritAnOrphanFlag() throws Exception {
        db.edit().putBoolean("resume0",true).commit();
        int slot=new RuleFile(0,0).add(db);
        assertFalse(db.getBoolean("resume"+slot,false));
    }
    @Test public void unknownBatteryDoesNotSelectElse() throws Exception {
        RuleSignal signal=new RuleSignal(-1,false,false,null,null);
        RuleFile rule=new RuleFile(3000,3);
        assertNull(signal.condition(3));
        assertEquals(Boolean.FALSE,new RuleSignal(49,false,false,null,null).condition(3));
        assertEquals(Boolean.TRUE,new RuleSignal(50,false,false,null,null).condition(3));
        assertFalse(Sequences.simulate(rule,signal,signal,"2").contains("Иначе"));
    }
    @Test public void missingSensorIsNotShownAsFalse() throws Exception {
        RuleSignal signal=new RuleSignal(-1,false,false,null,null);
        RuleFile rule=new RuleFile(RuleFile.encode(0,0,6,0,0),3);
        String text=Sequences.simulate(rule,signal,signal,"2");
        assertTrue(text,text.contains("нет данных"));assertFalse(text.contains("• нет\n"));assertFalse(text.contains("Иначе"));
    }
}
