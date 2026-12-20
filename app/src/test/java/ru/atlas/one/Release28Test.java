package ru.atlas.one;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import android.content.*;
import android.app.job.JobScheduler;
import org.json.JSONObject;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class Release28Test {
    Context c;SharedPreferences db;
    @Before public void init(){
        c=RuntimeEnvironment.getApplication();db=c.getSharedPreferences(SettingsTransfer.RULES,0);
    }
    @Test public void reportDoesNotExportFreeText(){
        Map<String,Object> fields=new HashMap<>();
        for(String key:new String[]{"token","Wi-Fi","PSS, КиБ","Заданий","адрес","Android API"})
            fields.put(key,"Bearer 09876 192.168.0.9 secret /data/user/1 SSID=Net");
        fields.put("На паузе",3);
        String text=PrivateReport.summarize(fields);
        assertFalse(text.contains("secret"));assertTrue(text.contains("На паузе · 3"));
    }
    @Test public void duplicateImportsRemainDisabledAfterRecovery()throws Exception{
        RuleFile file=RuleFile.read(new RuleFile(31100,2).json());
        assertTrue(file.preview().contains(RulesPage.ELSE[2]));
        assertTrue(file.preview().contains(RulesPage.IF[1]));
        assertEquals(0,file.add(db));assertEquals(1,file.add(db));
        JSONObject archived=SettingsTransfer.exportData(c,false,true);
        db.edit().clear().commit();SettingsTransfer.apply(c,archived,false,true);
        RuleJob.recover(c);
        assertEquals(31100,db.getInt("draft1",-1));assertFalse(db.contains("rule1"));
        assertNull(c.getSystemService(JobScheduler.class).getPendingJob(RulesPage.BASE+1));
        for(int n=2;n<Sequences.MAX;n++)assertEquals(n,file.add(db));
        try{file.add(db);fail();}catch(IOException expected){}
    }
    @Test public void malformedRuleCannotChangeScheduler()throws Exception{
        for(int n:new int[]{-1,35000,10301,40000,99})try{new RuleFile(n,0);fail();}catch(IOException ok){}
        try{RuleFile.read(new RuleFile(10000,0).json().replace("}",",\"url\":\"x\"}"));fail();}catch(IOException ok){}
        assertTrue(db.getAll().isEmpty());
    }
    @Test public void fourExtraSwitchesAreIndependent()throws Exception{
        for(int k=4;k<8;k++){
            BackgroundPage.change(c,k,true);
            for(int i=0;i<8;i++)assertEquals(k==i,BackgroundPage.paused(c,i));
            BackgroundPage.change(c,k,false);
        }
    }
    @Test public void diskFullAndRetryAndTampering()throws Exception{
        File dir=Files.createTempDirectory(c.getCacheDir().toPath(),"trial").toFile();
        File file=new File(dir,"original");byte[] data=new byte[150000];new Random(9).nextBytes(data);Files.write(file.toPath(),data);
        String sha;
        try(InputStream in=new FileInputStream(file)){sha=DocumentsPage.digest(in,null);}
        try{RestoreTrial.check(dir,file,sha,f->new FileOutputStream(f){
            @Override public void write(byte[] b,int off,int len)throws IOException{super.write(b,off,20);throw new IOException("ENOSPC");}
        });fail();}catch(IOException e){assertEquals("ENOSPC",e.getMessage());}
        assertEquals(1,dir.list().length);assertArrayEquals(data,Files.readAllBytes(file.toPath()));
        assertTrue(RestoreTrial.check(dir,file,sha,FileOutputStream::new).contains(sha));
        try{RestoreTrial.check(dir,file,"bad",FileOutputStream::new);fail();}catch(IOException e){assertTrue(e.getMessage().contains("SHA-256"));}
        assertEquals(1,dir.list().length);assertArrayEquals(data,Files.readAllBytes(file.toPath()));
    }

    @Test public void sessionRightsMayOnlyDecrease(){
        CastService.Grant grant=new CastService.Grant("phone",true,true);
        grant.revoke(true);assertFalse(grant.sound);assertTrue(grant.remote);
        grant.revoke(false);assertFalse(grant.remote);assertFalse(grant.sound);
        assertTrue(grant.description().contains("phone"));
    }
    @Test public void downloadMayBeCancelledWithoutPersistingRemoteInfo()throws Exception{
        try{ru.tools.Downloads.run("SFTP","Каталог",()->{
            InputStream in=ru.tools.Downloads.track(new ByteArrayInputStream(new byte[10]));
            assertEquals(0,in.read());
            ru.tools.Downloads.list().get(0).cancel();
            return in.read();
        });fail();}catch(InterruptedIOException expected){}
        assertTrue(ru.tools.Downloads.list().get(0).label().contains("Отменено"));
        assertEquals(3,(int)ru.tools.Downloads.run("HTTPS","Кэш",()->3));
        assertFalse(ru.tools.Downloads.list().get(0).active());
    }
    @Test public void downloadPageOpens(){
        try(org.robolectric.android.controller.ActivityController<ru.torrent.DownloadPage> page=
            Robolectric.buildActivity(ru.torrent.DownloadPage.class).setup()){assertFalse(page.get().isFinishing());}
    }

    @Test public void groupReportsPerDevice()throws Exception{
        org.json.JSONArray rgb=new org.json.JSONArray("[41,98,143]");
        JSONObject state=new JSONObject().put("state","on").put("attributes",new JSONObject().put("brightness",128).put("rgb_color",rgb));
        assertTrue(HomeLink.matches(state,50,rgb));
        assertFalse(HomeLink.matches(state,90,rgb));
        assertFalse(HomeLink.matches(state.put("state","unavailable"),50,rgb));
    }
}