package ru.torrent;

import android.app.*;
import android.content.*;
import android.app.job.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class AutomationTest {
    Context context=RuntimeEnvironment.getApplication();
    Policy policy=new Policy(context);
    Jobs jobs=new Jobs(context);
    static final String FEED="https://example.org/test.xml";
    static String id(int n){return String.format(Locale.ROOT,"%040x",n);}
    @Before public void enable(){
        policy.prefs.edit().putBoolean("auto",true).putBoolean("rss",false).putInt("battery",0).putInt("parallel",2).apply();
    }
    void waiting(int n)throws Exception{
        Engine.Meta meta=new Engine.Meta(id(n),"Item "+n,1,12,null);
        Jobs.Item item=new Jobs.Item(meta);item.added=n;item.note="untouched";
        jobs.add(meta,null,new byte[]{1,2},item);policy.enqueue(item.id,true);
    }
    @Test public void pauseAllIncludesJobsWaitingOutsideWindow()throws Exception{
        waiting(1);waiting(2);
        Transfer service=Robolectric.setupService(Transfer.class);
        try{service.onStartCommand(new Intent().setAction(Transfer.STOP),0,1);}
        finally{service.onDestroy();}
        Policy reopened=new Policy(context);assertFalse(reopened.waiting(id(1)));assertFalse(reopened.waiting(id(2)));
    }
    void runSlice()throws Exception{
        Automation service=Robolectric.setupService(Automation.class);
        try{
            assertTrue(service.onStartJob(null));
            for(int i=0;i<150&&!policy.prefs.contains("last");i++)Thread.sleep(20);
            assertTrue("job did not finish",policy.prefs.contains("last"));
        }finally{service.onStopJob(null);service.onDestroy();}
    }
    @Test public void brokenFirstDescriptorDoesNotStarveNextJob()throws Exception{
        waiting(1);waiting(2);waiting(3);policy.enqueue(id(3),false);
        runSlice();
        assertNotEquals("untouched",jobs.get(id(1)).note);
        assertNotEquals("untouched",jobs.get(id(2)).note);
        assertEquals("untouched",jobs.get(id(3)).note);
    }
    @Test public void activeForegroundJobLeavesRoomForScheduledJobs()throws Exception{
        waiting(1);waiting(2);
        Transfer.Live foreground=new Transfer.Live(jobs.get(id(1)));foreground.running=true;
        Transfer.active.put(id(1),foreground);
        try{runSlice();assertNotEquals("untouched",jobs.get(id(2)).note);}
        finally{Transfer.active.remove(id(1));}
    }
    @Test public void clockUsesMinutesAndSelectedWeekdays()throws Exception{
        policy.prefs.edit().putInt("days",0).apply();
        assertFalse("no day enabled",policy.blocked().isEmpty());
    }
    @Test public void weeklyPanelOffersTimeAndFilterPreview()throws Exception{
        try(org.robolectric.android.controller.ActivityController<Torrents> owner=Robolectric.buildActivity(Torrents.class).setup()){
            Torrents t=owner.get();t.tools.automation();AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
            ArrayList<View> matches=new ArrayList<>();
            d.getWindow().getDecorView().findViewsWithText(matches,"Проверить ленту",View.FIND_VIEWS_WITH_TEXT);
            assertFalse(matches.isEmpty());matches.get(0).performClick();
            assertTrue(jobs.list().isEmpty());d.dismiss();
        }
    }
    void rss(){
        policy.prefs.edit().putBoolean("rss",true).putString("term","doc").putString("feed",FEED)
            .putString("exclude","trailer, черновик").putInt("mb",100).apply();
    }
    static class Reader implements Automation.Reader{
        public byte[] fetch(String link)throws IOException{return new byte[]{Byte.parseByte(link.substring(link.lastIndexOf('/')+1))};}
        public Engine.Meta parse(String link,byte[] data){return new Engine.Meta(id(data[0]),"Sample",1,12,null);}
    }
    @Test public void excludesAndGlobalFileLimitApplyToRss()throws Exception{
        rss();
        List<Sources.Result> results=Arrays.asList(new Sources.Result("Doc TRAILER",FEED+"/1"),
            new Sources.Result("doc Черновик",FEED+"/2"),new Sources.Result("Doc 3",FEED+"/3"));
        policy.prefs.edit().putInt("limitMb",7).apply();
        int count=Automation.importEntries(policy,jobs,FEED,"doc",results,new Reader());
        assertEquals(1,count);assertNull(jobs.get(id(1)));assertNull(jobs.get(id(2)));
        assertEquals(7L*1048576,jobs.get(id(3)).cap);
    }
    @Test public void firstFifteenUnchangedEntriesCannotHideLaterMatches()throws Exception{
        rss();List<Sources.Result> rows=new ArrayList<>();
        for(int i=1;i<=16;i++){
            if(i<=15)policy.prefs.edit().putBoolean("seen."+id(i),true).apply();
            rows.add(new Sources.Result("Doc "+i,FEED+"/"+i));
        }
        for(int round=0;round<2;round++)Automation.importEntries(policy,jobs,FEED,"doc",rows,new Reader());
        assertNotNull(jobs.get(id(16)));
    }
    @Test public void ruleChangeDuringFetchCancelsImport()throws Exception{
        rss();
        int count=Automation.importEntries(policy,jobs,FEED,"doc",Collections.singletonList(new Sources.Result("Doc #1",FEED+"/1")),new Reader(){
            @Override public byte[] fetch(String link)throws IOException{
                policy.prefs.edit().putString("exclude","doc").apply();return super.fetch(link);
            }
        });
        assertEquals(0,count);assertTrue(jobs.list().isEmpty());
    }
    @Test public void interruptedCopyIsNotReportedAsFinished()throws Exception{
        waiting(1);Jobs.Item item=jobs.get(id(1));item.destination="content://files/tree/card";
        assertTrue(Jobs.child(jobs.staging,item.id).mkdirs());
        jobs.complete(item);
        Jobs.Item restored=new Jobs(context).get(item.id);
        assertTrue(restored.done);assertFalse(restored.exported);assertNotEquals("Готово",restored.note);
    }
    @Test public void overnightWeekdaysIncludePreviousEveningAndStopAtEndMinute(){
        Calendar time=new GregorianCalendar(2026,Calendar.JUNE,1,22,29); // Monday
        policy.prefs.edit().putInt("days",1).putInt("startMinute",1350).putInt("endMinute",375).apply();
        assertFalse(policy.scheduled(time));time.add(Calendar.MINUTE,1);assertTrue(policy.scheduled(time));
        time.set(2026,Calendar.JUNE,2,6,14);assertTrue(policy.scheduled(time));
        time.add(Calendar.MINUTE,1);assertFalse(policy.scheduled(time));
        time.set(2026,Calendar.JUNE,2,23,0);assertFalse(policy.scheduled(time));
        policy.prefs.edit().putInt("days",64).apply();
        time.set(2026,Calendar.JUNE,1,4,0);assertTrue(policy.scheduled(time));
    }
    @Test public void oldWholeHoursConvertedWithoutChangingStart()throws Exception{
        policy.prefs.edit().putInt("from",21).putInt("until",7).apply();
        assertEquals(1260,policy.from());assertEquals(420,policy.until());
        assertEquals(5,Rules.minute("00:05"));assertEquals(1439,Rules.minute("23:59"));
        assertThrows(IOException.class,()->Rules.minute("24:00"));assertThrows(IOException.class,()->Rules.minute("12:60"));
    }
    @Test public void fourParallelThenNextWithoutDoubleStarting()throws Exception{
        parallelRun(4);
    }
    @Test public void eightParallelThenNextWithoutDoubleStarting()throws Exception{
        parallelRun(8);
    }
    private void parallelRun(int slots)throws Exception{
        for(int n=1;n<=slots+2;n++)waiting(n);
        policy.prefs.edit().putInt("parallel",slots).apply();
        java.util.concurrent.CountDownLatch ready=new java.util.concurrent.CountDownLatch(slots);
        java.util.concurrent.atomic.AtomicInteger peak=new java.util.concurrent.atomic.AtomicInteger();
        Set<String> ids=java.util.concurrent.ConcurrentHashMap.newKeySet();
        int total=new ScheduledQueue(policy,jobs,live->{
            ready.countDown();
            try{ready.await(5,java.util.concurrent.TimeUnit.SECONDS);}catch(InterruptedException ex){Thread.currentThread().interrupt();}
            peak.accumulateAndGet(Transfer.active.size(),Math::max);ids.add(live.id);
        }).run();
        assertEquals(slots,peak.get());assertEquals(slots+2,total);assertEquals(slots+2,ids.size());assertTrue(Transfer.active.isEmpty());
    }
    @Test public void interruptedCopyRemainsEligibleWithoutRestartingSeed()throws Exception{
        waiting(1);Jobs.Item item=jobs.get(id(1));item.destination="content://files/tree/card";
        assertTrue(Jobs.child(jobs.staging,item.id).mkdirs());jobs.complete(item);
        List<String> copy=new ArrayList<>();
        new ScheduledQueue(policy,jobs,live->{if(!live.seeding)copy.add(live.id);}).run();
        assertEquals(Collections.singletonList(item.id),copy);
        item.exported=true;jobs.save(item);
        assertEquals(0,new ScheduledQueue(policy,jobs,live->fail("copy already verified")).run());
    }
    @Test public void capDoesNotOverwriteAUsersSmallerSelection()throws Exception{
        policy.prefs.edit().putInt("limitMb",20).apply();
        assertEquals(1048576,policy.cap(1048576));assertEquals(20971520,policy.cap(0));
        policy.prefs.edit().putInt("limitMb",0).apply();assertEquals(0,policy.cap(0));
    }
    @Test public void wifiAndDaySettingsAreRestoredAfterSave()throws Exception{
        try(org.robolectric.android.controller.ActivityController<Torrents> owner=Robolectric.buildActivity(Torrents.class).setup()){
            Torrents t=owner.get();t.tools.automation();
            AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
            ArrayList<View> controls=new ArrayList<>();
            d.getWindow().getDecorView().findViewsWithText(controls,"Время начала",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            ((EditText)controls.get(0)).setText("22:45");
            controls.clear();
            d.getWindow().getDecorView().findViewsWithText(controls,"Воскресенье",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            controls.get(0).performClick();d.getButton(-1).performClick();
            assertEquals(1365,new Policy(context).from());assertEquals(63,new Policy(context).days());
            t.tools.settings();d=ShadowAlertDialog.getLatestAlertDialog();controls.clear();
            d.getWindow().getDecorView().findViewsWithText(controls,"Только по Wi-Fi",View.FIND_VIEWS_WITH_TEXT);
            controls.get(0).performClick();d.getButton(-1).performClick();
            assertTrue(new Policy(context).wifi());
        }
    }
    @Test public void retryChecksExistingFilesAndProtectsChangedOriginal()throws Exception{
        waiting(1);Jobs.Item job=jobs.get(id(1));job.destination="content://files/tree/card";job.mask="110";
        File dir=Jobs.child(jobs.staging,job.id);assertTrue(dir.mkdirs());
        java.nio.file.Files.write(new File(dir,"one").toPath(),new byte[]{1});
        java.nio.file.Files.write(new File(dir,"two").toPath(),new byte[]{2});
        CopyPlan plan=new CopyPlan(jobs,job);
        plan.prepare(dir,Arrays.asList(new Selection.Part(0,"one",1,0),new Selection.Part(1,"two",1,1),
            new Selection.Part(2,"ignored",1,2)),()->false);
        jobs.complete(job);File local=Jobs.child(jobs.downloads,job.id);
        Map<String,byte[]> copied=new HashMap<>();
        CopyPlan.Target target=new CopyPlan.Target(){
            public byte[] read(String name,java.util.function.BooleanSupplier stop)throws Exception{
                return java.security.MessageDigest.getInstance("SHA-256").digest(copied.get(name));
            }
            public String write(File file,String path,byte[] sha,java.util.function.BooleanSupplier stop)throws Exception{
                assertNull("verified file written twice",copied.put(path,java.nio.file.Files.readAllBytes(file.toPath())));return path;
            }
        };
        assertThrows(InterruptedIOException.class,()->plan.copy(local,target,()->copied.size()>=1));
        assertEquals(1,copied.size());
        java.nio.file.Files.write(new File(local,"two").toPath(),new byte[]{8});
        CopyPlan again=new CopyPlan(jobs,jobs.get(id(1)));
        assertThrows(IOException.class,()->again.copy(local,target,()->false));assertEquals(1,copied.size());
        java.nio.file.Files.write(new File(local,"two").toPath(),new byte[]{2});
        assertEquals(2,again.copy(local,target,()->false));assertEquals(2,copied.size());
        assertArrayEquals(new byte[]{2},copied.get("two"));
        copied.get("one")[0]=3;assertThrows(IOException.class,()->again.copy(local,target,()->false));
    }
    @Test public void tappingScheduleSummaryOpensAccessibleControls()throws Exception{
        RuntimeEnvironment.setQualifiers("w320dp-h568dp-port-mdpi");
        try(org.robolectric.android.controller.ActivityController<Torrents> owner=Robolectric.buildActivity(Torrents.class).setup()){
            Torrents t=owner.get();ArrayList<View> controls=new ArrayList<>();
            t.getWindow().getDecorView().findViewsWithText(controls,"Автоматизация",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            assertFalse(controls.isEmpty());View summary=controls.get(0);assertTrue(summary.performClick());
            AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertTrue(d.isShowing());d.dismiss();
        }
    }
}
