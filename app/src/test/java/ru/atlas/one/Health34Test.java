package ru.atlas.one;
import android.content.*;
import org.json.*;
import java.util.*;
import java.time.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class Health34Test {
    final Context c=RuntimeEnvironment.getApplication();
    final SharedPreferences p=c.getSharedPreferences("health34",0);
    @Test public void signalSummaryDoesNotExportIdentifiers()throws Exception{
        JSONArray a=new JSONArray();
        for(int i=0;i<4;i++)a.put(new JSONObject().put("label","Private").put("time",i).put("ssid","secret").put("mhz",5180).put("band","5").put("signal",-60-i).put("seconds",9));
        assertEquals("unix_ms,band_mhz,rssi_dbm,observed_s\n1,5000,-61,9\n2,5000,-62,9\n",WifiSurvey.csv(a,1,3));
        assertTrue(WifiSurvey.summary(a).contains("-61.5"));
    }
    @Test public void httpsEndpointBoundaries()throws Exception{
        for(String bad:new String[]{"ftp://h/","https://a@b/","https://x/?k=123","https://h:80","file:///test"})try{WifiSurvey.endpoint(bad);fail();}catch(IllegalArgumentException expected){}
        assertEquals("example.org",WifiSurvey.endpoint("https://example.org/").getHost());
        assertTrue(WifiSurvey.times(Arrays.asList(400L,50L,30L),1,1).contains("50.0 мс · P95 400"));
    }
    @Test public void scheduleThroughMidnight(){
        p.edit().putInt("night.mode",2).apply();
        Calendar cal=new GregorianCalendar(2026,11,24,22,0);
        assertEquals("AMOLED",OnePalette.effective(p,cal));
        long end=OnePalette.boundary(cal);cal.add(Calendar.HOUR,4);assertEquals(end,OnePalette.boundary(cal));
        cal.setTimeInMillis(end);assertEquals("Светлая",OnePalette.effective(p,cal));
    }
    @Test public void dynamicFolderExclusion(){
        p.edit().putString("auto.0","файл").apply();HomeTiles home=new HomeTiles(p);
        assertFalse(home.folder(Section.FILES).isEmpty());
        p.edit().putBoolean("auto.0.FILES",true).apply();assertTrue(home.folder(Section.FILES).isEmpty());
    }
    RuleFile rule(String name)throws Exception{return new RuleFile(RuleFile.encode(4,540,0,1,0),0,name,"",false,"",false);}
    @Test public void forecastDoesNotExecute()throws Exception{
        RuleFile r=rule("Утро");r.write(p.edit(),0,false).apply();
        assertTrue(ScheduleTools.overlapping(p,1,rule("Окно")).contains("Утро"));
        rule("Окно").write(p.edit(),1,false).apply();
        Map<String,?> before=p.getAll();
        RuleSignal event=new RuleSignal(50,true,true,true,true);
        String forecast=ScheduleTools.week(p,LocalDate.of(2026,12,20),event,event,ZoneOffset.UTC);
        assertEquals(7,forecast.split("Совпадение",-1).length-1);assertEquals(before,p.getAll());
    }
    @Test public void manualConfirmationSingleUse()throws Exception{
        RuleFile r=rule("Утро");
        r.write(p.edit(),0,false).putString("nonce.0","value").putLong("expiry.0",android.os.SystemClock.elapsedRealtime()+10000)
         .putBoolean("ask.0",true).putString("review.0",r.json()).apply();
        assertFalse(ScheduleTools.valid(p,0,"bad",true));assertTrue(ScheduleTools.valid(p,0,"value",true));
        assertFalse(ScheduleTools.valid(p,0,"value",true));
        p.edit().putString("nonce.0","value").putLong("expiry.0",0).apply();assertFalse(ScheduleTools.valid(p,0,"value",false));
        p.edit().putLong("expiry.0",android.os.SystemClock.elapsedRealtime()+5000).putString("name0","changed").apply();
        assertFalse(ScheduleTools.valid(p,0,"value",false));
    }
    @Test public void storageHysteresis(){
        assertTrue(StorageWatch.low(false,1,2,3));assertTrue(StorageWatch.low(true,2,2,3));assertFalse(StorageWatch.low(true,3,2,3));
    }
    @Test public void safeHomeRetainsData(){
        c.getSharedPreferences("home_start",0).edit().putInt("failed",3).apply();
        c.getSharedPreferences(OnePalette.PREFS,0).edit().putString("order","FILES").apply();
        try(org.robolectric.android.controller.ActivityController<Dashboard> ctl=Robolectric.buildActivity(Dashboard.class).setup()){
            assertEquals("FILES",c.getSharedPreferences(OnePalette.PREFS,0).getString("order",""));
            assertEquals(3,c.getSharedPreferences("home_start",0).getInt("failed",0));
        }
    }

    @Test public void incompleteComparisonAvoidsFalseDeletion(){
        FolderAudit.Snapshot first=new FolderAudit.Snapshot(),second=new FolderAudit.Snapshot();
        first.files.put("entry","12 sum");second.skipped=1;
        String out=first.compare(second,new StringBuilder());
        assertTrue(out.contains("Не проверено"));assertFalse(out.contains("Удалён"));
    }

    @Test public void missingRoomImportsAsDisabledAndRebinds()throws Exception{
        int code=RuleFile.encode(0,0,0,3,Section.LIGHT.ordinal());
        RuleFile original=new RuleFile(code,0,"Освещение","",false,"",false,"Кабинет");
        RuleFile restored=RuleFile.read(original.json());
        assertTrue(original.same(restored));
        int slot=restored.add(p);
        assertTrue(p.contains("draft"+slot));assertFalse(p.contains("rule"+slot));
        assertTrue(RuleArchive.find(p,"кабинет").contains(slot));
        assertFalse(ru.volna.LightActivity.localRooms(c).contains(restored.room));
        RuleFile local=new RuleFile(code,0,"Освещение","",false,"",false,"Зал");
        local.write(p.edit(),slot,false).apply();assertTrue(RuleFile.load(p,slot).same(local));
        assertFalse(RuleArchive.find(p,"кабинет").contains(slot));
        try{new RuleFile(0,0,"Неверно","",false,"",false,"Зал");fail();}catch(java.io.IOException expected){}
        RuleFile legacy=RuleFile.blank(0);
        assertTrue(legacy.same(RuleFile.read(legacy.json())));
    }
}
