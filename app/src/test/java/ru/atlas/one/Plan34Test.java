package ru.atlas.one;
import android.content.*;
import java.io.*;
import java.util.*;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class Plan34Test {
    final Context ctx=RuntimeEnvironment.getApplication();
    final SharedPreferences prefs=ctx.getSharedPreferences("test34",0);

    @Test public void hundredProfileChanges(){
        for(int i=0;i<3;i++){
            if(i>0)assertTrue(LayoutProfiles.restore(prefs,i));
            prefs.edit().putBoolean("hide.FILES",i==1).putInt("color.FILES",0xff000000+i).apply();
        }
        for(int i=0;i<100;i++){
            assertTrue(LayoutProfiles.restore(prefs,i%3));
            assertEquals(i%3,prefs.getInt("layout.active",-1));
            assertEquals(i%3==1,prefs.getBoolean("hide.FILES",true));
            assertEquals(0xff000000+i%3,prefs.getInt("color.FILES",0));
        }
    }
    @Test public void historyExpiryAndSignal()throws Exception{
        JSONArray data=new JSONArray("[{\"at\":10},{\"at\":20},{\"at\":30}]");
        assertEquals(2,WifiJournal.keep(data,20).length());
        String s=WifiActivity.describeSignal(new int[]{-111,-80,-30,0,-40,-65},5);
        assertTrue(s,s.contains("-52.5")&&s.contains("-80")&&s.contains("пропусков 1")&&!s.contains("-111"));
    }
    @Test public void sealedBackupRejectedBeforeApply()throws Exception{
        char[] pass="device-test-34".toCharArray();
        byte[] original=SettingsTransfer.exportData(ctx,true,true).toString().getBytes("UTF-8");
        byte[] copy=SettingsTransfer.crypt(true,original,pass);
        assertArrayEquals(original,SettingsTransfer.crypt(false,copy,pass));
        copy[copy.length-1]^=1;
        try{SettingsTransfer.crypt(false,copy,pass);fail();}catch(java.security.GeneralSecurityException expected){}
        assertArrayEquals(original,SettingsTransfer.exportData(ctx,true,true).toString().getBytes("UTF-8"));
    }
    @Test public void secretFreeReport() throws android.content.pm.PackageManager.NameNotFoundException {
        String trap="token_34 https://example.org?a=secret /sdcard/sensitive/ DemoSerial";
        HashMap<String,Object> data=new HashMap<>();
        data.put("Android API",35);data.put("PSS, КиБ",trap);data.put("err",trap);data.put(trap,1);
        String version=ctx.getPackageManager().getPackageInfo(ctx.getPackageName(),0).versionName;
        assertFalse(android.text.TextUtils.isEmpty(version));
        assertEquals("Атлас One · "+version+"\n\nAndroid API · 35",PrivateReport.summarize(data));
    }
    @Test public void dstUsesOneDay(){
        java.time.ZoneId zone=java.time.ZoneId.of("Europe/Berlin");
        long first=java.time.Instant.parse("2025-10-26T00:31:00Z").toEpochMilli();
        assertEquals(RuleSignal.day(first,zone,150),RuleSignal.day(first+3600000L,zone,150));
    }
    @Test public void rulesAreImmutableBetweenEdits()throws Exception{
        RuleFile first=new RuleFile(0,0,"Первый","01",false,"",false);
        first.write(prefs.edit(),0,false).apply();
        RuleFile snapshot=RuleFile.load(prefs,0);
        RuleFile next=new RuleFile(0,0,"Второй","02",false,"",false);
        SharedPreferences.Editor save=prefs.edit();
        RuleArchive.remember(prefs,save,0,first);
        next.write(save,0,false).apply();
        assertEquals("01",snapshot.tail);assertEquals("02",RuleFile.load(prefs,0).tail);
        RuleFile old=RuleFile.read(new JSONArray(prefs.getString("versions.0","")).getJSONObject(0).getString("json"));
        assertTrue(old.same(first));assertEquals(Collections.singletonList(0),RuleArchive.find(prefs,"второй"));
        prefs.edit().putStringSet("exclude.0",Collections.singleton(java.time.LocalDate.now().toString())).apply();
        assertTrue(RuleArchive.excluded(prefs,0,System.currentTimeMillis()));
        assertFalse(RuleArchive.excluded(prefs,1,System.currentTimeMillis()));
        RuleFile clash=new RuleFile(RuleFile.encode(0,0,1,0,0),0,"Конфликт","",false,"8",false);
        assertFalse(RuleArchive.conflict(clash).isEmpty());
    }
}
