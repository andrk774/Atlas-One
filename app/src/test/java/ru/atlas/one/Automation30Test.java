package ru.atlas.one;

import android.app.AlertDialog;
import android.app.job.JobScheduler;
import android.content.*;
import android.view.View;
import android.widget.ListView;
import java.time.*;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Automation30Test {
    private Context c;
    private SharedPreferences db;
    @Before public void setup(){
        c=RuntimeEnvironment.getApplication();db=c.getSharedPreferences(SettingsTransfer.RULES,0);
    }
    private RuleFile rule(int when,int value)throws Exception{
        return new RuleFile(RuleFile.encode(when,value,1,0,0),2);
    }
    private boolean observe(RuleFile rule,RuleSignal signal,long now,boolean init){
        SharedPreferences.Editor edit=db.edit();
        boolean fired=RuleJob.record(rule,0,db,edit,now,signal,init);edit.apply();return fired;
    }
    @Test public void archiveAndDisabledImport()throws Exception{
        for(int i=0;i<RulesPage.WHEN.length;i++){
            int n=i==RuleFile.CLOCK?1439:i==RuleFile.HIGH?95:i==RuleFile.LOW?15:0;
            RuleFile rule=rule(i,n),copy=RuleFile.read(rule.json());
            assertEquals(rule.code,copy.code);assertEquals(i,copy.when);assertEquals(n,copy.parameter);
            assertTrue(SettingsTransfer.valid("rule0",copy.code,false));
        }
        assertFalse(RuleFile.validCode(1_040_300)); // open a screen from a scheduled rule
        assertFalse(RuleFile.validCode(1_441_040_100)); // 24:00
        assertFalse(RuleFile.validCode(102_050_000)); // battery 101%
        assertFalse(RuleFile.validCode(2_070_000)); // Wi-Fi with unexpected parameter
        assertFalse(RuleFile.validCode(Integer.MAX_VALUE));
        RuleFile daily=rule(RuleFile.CLOCK,480);
        assertEquals(0,daily.add(db));assertTrue(daily.preview().contains("08:00"));
        int bt=rule(RuleFile.BT_ON,0).code;
        db.edit().putInt("rule1",bt).putBoolean("sample1",true).apply();
        JSONObject backup=SettingsTransfer.exportData(c,false,true);
        assertFalse(backup.toString().contains("sample"));
        db.edit().clear().commit();SettingsTransfer.apply(c,backup,false,true);
        JobScheduler scheduler=c.getSystemService(JobScheduler.class);
        assertNull(scheduler.getPendingJob(RulesPage.BASE));
        assertEquals(900000L,scheduler.getPendingJob(RulesPage.BASE+1).getIntervalMillis());
        assertEquals(bt,db.getInt("rule1",-1));
        BackgroundPage.change(c,0,true);assertNull(scheduler.getPendingJob(RulesPage.BASE+1));
        BackgroundPage.change(c,0,false);assertNotNull(scheduler.getPendingJob(RulesPage.BASE+1));
    }
    @Test public void thresholdAndConnectivityEdges()throws Exception{
        RuleSignal before=new RuleSignal(65,false,false,false,false);
        RuleSignal after=new RuleSignal(20,true,true,true,true);
        for(int trigger:new int[]{RuleFile.LOW,RuleFile.JOIN,RuleFile.BT_ON,RuleFile.AUDIO}){
            RuleFile rule=rule(trigger,trigger==RuleFile.LOW?20:0);
            assertFalse(observe(rule,before,0,true));assertTrue(observe(rule,after,1,false));
            assertFalse(observe(rule,after,2,false));assertFalse(observe(rule,before,3,false));
            assertTrue(observe(rule,after,4,false));
        }
        for(int trigger:new int[]{RuleFile.HIGH,RuleFile.LEAVE,RuleFile.BT_OFF,RuleFile.AUDIO_OFF}){
            RuleFile rule=rule(trigger,trigger==RuleFile.HIGH?65:0);
            assertFalse(observe(rule,after,0,true));assertTrue(observe(rule,before,1,false));
            assertFalse(observe(rule,before,2,false));
        }
        RuleSignal missing=new RuleSignal(-1,false,false,null,null);
        assertNull(missing.condition(6));assertNull(missing.active(rule(RuleFile.LOW,50)));
        RuleFile bluetooth=rule(RuleFile.BT_OFF,0);
        assertFalse(observe(bluetooth,after,0,true));assertFalse(observe(bluetooth,missing,1,false));
        assertFalse(observe(bluetooth,before,2,false));
    }
    @Test public void dailyTimeHandlesDelayedJobAndDst()throws Exception{
        RuleFile daily=rule(RuleFile.CLOCK,1435);
        long now=LocalDate.of(2025,10,1).atTime(23,40).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        assertFalse(observe(daily,null,now,true));
        assertTrue(observe(daily,null,now+25*60000L,false));
        assertFalse(observe(daily,null,now+60*60000L,false));
        ZoneId zone=ZoneId.of("Europe/Berlin");
        LocalDate date=LocalDate.of(2025,10,26);
        ZonedDateTime first=date.atTime(2,45).atZone(zone);
        assertEquals(RuleSignal.day(first.toInstant().toEpochMilli(),zone,150),
            RuleSignal.day(first.plusMinutes(30).toInstant().toEpochMilli(),zone,150));
    }
    @Test public void folderColorValidationAndRestore()throws Exception{
        assertTrue(SettingsTransfer.valid("folder.MEDIA","Избранное",true));
        assertTrue(SettingsTransfer.valid("color.MEDIA",0xffaf1122,true));
        for(String invalid:new String[]{""," "," А","x\ny","q".repeat(33)})
            assertFalse(SettingsTransfer.valid("folder.MEDIA",invalid,true));
        assertFalse(SettingsTransfer.valid("color.MEDIA",0x00ffddaa,true));
        assertFalse(SettingsTransfer.valid("color.UNKNOWN",0xffffffff,true));
        SharedPreferences home=c.getSharedPreferences(SettingsTransfer.HOME,0);
        home.edit().putInt("color.MEDIA",0xffaf1122).putString("folder.MEDIA","Медиа").apply();
        RuleJob.perform(c,0,2);
        home.edit().clear().putString("folder.FILES","Тест").apply();
        RuleJob.restore(c);
        assertEquals("Медиа",home.getString("folder.MEDIA",""));assertFalse(home.contains("folder.FILES"));
        assertEquals(0xffaf1122,home.getInt("color.MEDIA",0));
    }
    private void choose(View root,String node,int index){
        assertTrue(root.findViewWithTag("rule."+node).performClick());OneTest.waitUi();
        AlertDialog dialog=(AlertDialog)ShadowDialog.getLatestDialog();ListView list=dialog.getListView();
        list.performItemClick(list.getAdapter().getView(index,null,list),index,index);OneTest.waitUi();
    }
    @Test public void branchEditorSwapsDestinationsAndRestores()throws Exception{
        RuntimeEnvironment.setQualifiers("w390dp-h844dp-port-mdpi");
        try(var controller=Robolectric.buildActivity(RulesPage.class).setup()){
            View root=controller.get().findViewById(android.R.id.content);
            OneTest.layout(root,390,844);
            choose(root,"Когда",RuleFile.JOIN);choose(root,"Если",2);choose(root,"Иначе",2);
            OneTest.layout(root,390,844);OneTest.picture(root,390,844,"rules-30");
            assertTrue(OneTest.find(root,"Поменять ветви местами").performClick());
            controller.recreate();
            root=controller.get().findViewById(android.R.id.content);
            assertNotNull(OneTest.find(root.findViewWithTag("rule.Тогда"),RulesPage.THEN[1]));
            assertTrue(OneTest.find(root,"Сохранить сценарий").performClick());
            RuleFile saved=new RuleFile(db.getInt("rule0",-1),db.getInt("else0",-1));
            assertEquals(RuleFile.JOIN,saved.when);assertEquals(1,saved.task);assertEquals(1,saved.alternate);
        }
    }
}
