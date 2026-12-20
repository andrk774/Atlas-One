package ru.atlas.one;

import android.content.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.*;
import org.json.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class Release32Test {
    private final Context c=RuntimeEnvironment.getApplication();
    private final SharedPreferences desktop=c.getSharedPreferences(OnePalette.PREFS,0),rules=c.getSharedPreferences("atlas.rules",0);
    @Test public void profileDoesNotCopyUnrelatedData(){
        desktop.edit().putString("theme","AMOLED").putString("other","keep").putBoolean("hide.WIFI",true).apply();
        assertTrue(LayoutProfiles.restore(desktop,1));assertFalse(desktop.contains("theme"));
        desktop.edit().putString("theme","Светлая").apply();
        assertTrue(LayoutProfiles.restore(desktop,0));assertTrue(desktop.getBoolean("hide.WIFI",false));
        assertEquals("AMOLED",desktop.getString("theme",null));assertEquals("keep",desktop.getString("other",null));
        assertTrue(LayoutProfiles.restore(desktop,1));assertEquals("Светлая",desktop.getString("theme",null));
    }
    @Test public void restoreProfiles()throws Exception{
        desktop.edit().putString("theme","AMOLED").apply();LayoutProfiles.restore(desktop,1);
        desktop.edit().putString("theme","Светлая").apply();
        JSONObject export=SettingsTransfer.exportData(c,true,false);
        desktop.edit().clear().commit();SettingsTransfer.apply(c,export,true,false);
        assertEquals("Светлая",desktop.getString("theme",null));assertTrue(LayoutProfiles.restore(desktop,0));
        assertEquals("AMOLED",desktop.getString("theme",null));
        assertFalse(SettingsTransfer.valid("layout.0","{\"unknown\":true}",true));
    }
    @Test public void historyAndLock(){
        HomeTiles t=new HomeTiles(desktop);t.color(Section.FILES,0xff224488);
        t.assign("","Проект",Collections.singleton(Section.FILES));
        assertTrue(LayoutProfiles.restore(desktop,-1));
        assertEquals("",t.folder(Section.FILES));assertEquals(0xff224488,t.color(Section.FILES));
        desktop.edit().putBoolean("layout.lock",true).apply();t.color(Section.FILES,0);
        assertEquals(0xff224488,t.color(Section.FILES));assertFalse(LayoutProfiles.restore(desktop,1));
    }
    @Test public void archiveSeventh()throws Exception{
        for(int i=0;i<6;i++)rules.edit().putInt("rule"+i,0).commit();
        assertEquals(6,new RuleFile(0,0).add(rules));
        rules.edit().putString("name6","Запас").putString("tail6","120").putBoolean("resume6",true).apply();
        JSONObject data=SettingsTransfer.exportData(c,false,true);
        rules.edit().clear().commit();SettingsTransfer.apply(c,data,false,true);
        assertEquals("Запас",Sequences.name(rules,6));assertTrue(rules.getBoolean("resume6",false));
        assertFalse(rules.contains("rule6"));assertTrue(rules.contains("draft6"));
        for(int i=0;i<6;i++)assertTrue(rules.contains("rule"+i));
        assertFalse(Sequences.valid("tail6","789"));assertFalse(Sequences.valid("name48","неверно"));
    }
    @Test public void chainAndAlternate(){
        rules.edit().putString("tail7","21").apply();
        String report=RuleJob.evaluate(c,7,0,0,0);
        assertTrue(report.contains("2. Сохранены"));assertTrue(report.contains("3. Снимков"));
        assertTrue(rules.getString("log","").contains(report));
    }
    @Test public void virtualEvent()throws Exception{
        RuleFile rule=new RuleFile(RuleFile.encode(5,20,1,0,0),2);
        String text=Sequences.simulate(rule,new RuleSignal(60,false,true,false,false),new RuleSignal(15,false,false,false,false),"2");
        assertTrue(text.contains("Иначе"));assertFalse(rules.contains("desktop"));assertFalse(rules.contains("log"));
    }
    @Test public void daylightSaving()throws Exception{
        ZonedDateTime n=ZonedDateTime.of(2026,3,28,9,5,0,0,ZoneId.of("Europe/Berlin"));
        String slots=Sequences.next(new RuleFile(RuleFile.encode(4,150,0,0,0),0),n,0);
        assertTrue(slots,slots.contains("29.03.2026  03:30"));assertTrue(slots.contains("30.03.2026  02:30"));
    }
    @Test public void readStaticCalls()throws Exception{
        java.io.File f=java.io.File.createTempFile("demo",".class",c.getCacheDir());
        byte[] code=PocketVM.compile("public class Demo { public static void main(String[] x) throws Exception{java.net.URI.create(x[0]);} }").get("Demo");
        java.nio.file.Files.write(f.toPath(),code);
        assertTrue(ApiSurvey.inspect(f,"class").contains("Demo.main → java.net.URI.create"));
    }
    @Test public void searchCommands(){
        assertTrue(QuickAction.PAIR.matches("Два apk"));assertTrue(QuickAction.RECORD.matches("записать экран"));assertTrue(QuickAction.ROOMS.matches("свет комнаты"));
    }
    @Test public void remoteAndAccessibility(){
        try(org.robolectric.android.controller.ActivityController<Dashboard> ctrl=Robolectric.buildActivity(Dashboard.class).setup()){
            View base=ctrl.get().findViewById(android.R.id.content);OneTest.layout(base,392,820);
            View card=base.findViewWithTag("FILES");
            assertTrue(card.requestFocus());assertTrue(card.hasFocus());assertTrue(card.isClickable());
            assertEquals("android.widget.Button",card.createAccessibilityNodeInfo().getClassName());
            assertTrue(card.getContentDescription().toString().contains("Атлас"));
            card.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_CENTER));
            card.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DPAD_CENTER));
            OneTest.waitUi();assertNotNull(Shadows.shadowOf(ctrl.get()).getNextStartedActivity());
        }
    }
}
