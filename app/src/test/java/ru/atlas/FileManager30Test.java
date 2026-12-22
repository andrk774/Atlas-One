package ru.atlas;

import android.app.job.JobScheduler;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteDatabase;
import android.os.CancellationSignal;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import ru.atlas.one.AutoVersions;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class FileManager30Test {
    Context app;
    File folder;
    @Before public void setup()throws Exception{
        app=RuntimeEnvironment.getApplication();
        folder=Files.createTempDirectory(app.getCacheDir().toPath(),"manager-").toFile();
    }
    @After public void cleanup(){Ops.discard(folder);}
    private File create(String name,String text)throws Exception{
        File file=new File(folder,name);
        Files.write(file.toPath(),text.getBytes("UTF-8"));return file;
    }
    private String read(File file)throws Exception{return new String(Files.readAllBytes(file.toPath()),"UTF-8");}

    private String compareText(String original,String revised)throws Exception{
        File f=create("compare.txt",original),store=new File(app.getNoBackupFilesDir(),"snapshots");
        AutoVersions.manual(app,f);create("compare.txt",revised);AutoVersions.manual(app,f);
        List<FileHistory.Version> copies=FileHistory.list(store,f);
        assertEquals(2,copies.size());
        return FileHistory.compare(copies.get(0),copies.get(1));
    }
    @Test public void insertedTextDoesNotReplaceTail()throws Exception{
        String diff=compareText("intro\nretained\nend","intro\nline1\nline2\nretained\nend");
        assertTrue(diff,diff.contains("line1")&&diff.contains("line2"));
        assertFalse(diff,diff.contains("retained"));
    }
    @Test public void validReplacementCharacterIsText()throws Exception{
        String diff=compareText("word \uFFFD","amended");
        assertTrue(diff,diff.contains("amended")&&diff.contains("word"));
    }
    @Test public void showLateColumnDifference()throws Exception{
        String prefix="z".repeat(750);
        String diff=compareText(prefix+"BEFORE",prefix+"AFTER");
        assertTrue(diff,diff.contains("BEFORE")&&diff.contains("AFTER"));
    }
    @Test public void compareTwoSnapshots()throws Exception{
        File f=create("revision.txt","old\nunchanged"),store=new File(app.getNoBackupFilesDir(),"snapshots");
        AutoVersions.manual(app,f);create("revision.txt","new\nunchanged");AutoVersions.manual(app,f);
        List<FileHistory.Version> copies=FileHistory.list(store,f);
        String text=FileHistory.compare(copies.get(0),copies.get(1));
        assertTrue(text.contains("old")&&text.contains("new")&&text.contains("SHA-256"));
        assertFalse(text.contains("unchanged"));
        Files.write(copies.get(0).file.toPath(),new byte[]{7});
        try{FileHistory.compare(copies.get(0),copies.get(1));fail();}catch(IOException expected){}
    }
    @Test public void renameFallback()throws Exception{
        File f=create("untagged.jpg","demo");
        List<String> missing=new ArrayList<>();
        assertTrue(Changes.plan(Collections.singletonList(f),"{дата}-#",false,missing).isEmpty());
        assertEquals("untagged.jpg",missing.get(0));
        Map<File,File> plan=Changes.plan(Collections.singletonList(f),"{дата}-#",true,new ArrayList<>());
        assertTrue(plan.get(f).getName().endsWith("-001.jpg"));assertTrue(f.isFile());
    }

    @Test public void localCompletionsRespectLanguageAndCursor(){
        for(String[] c:new String[][]{{"java","pub","public"},{"kt","fu","fun"},{"py","pri","print"},
            {"xml","<View android:layout_w","android:layout_width"},{"smali","invoke-v","invoke-virtual"},{"smali",".me",".method"}}){
            CodeHints hints=CodeHints.forExtension(c[0]);
            assertTrue(c[2],hints.suggest(c[1],c[1].length()).contains(c[2]));
        }
        assertNull(CodeHints.forExtension("txt"));
        CodeHints java=CodeHints.forExtension("java");
        String code="int userCount = 5;\nuse";
        assertTrue(java.suggest(code,code.length()).contains("userCount"));
        assertTrue(java.suggest(code,-1).isEmpty());
    }

    @Test public void panesRefuseRememberedPathsOutsideRootAndConflicts()throws Exception{
        File child=new File(folder,"second");assertTrue(child.mkdir());
        assertTrue(Panes.allowed(folder,child));
        assertFalse(Panes.allowed(child,folder));
        File bin=new File(folder,".AtlasTrash");assertTrue(bin.mkdir());
        assertFalse(Panes.allowed(folder,bin));
        File one=create("one","1"),two=create("two","2");
        Files.write(new File(child,"two").toPath(),new byte[]{7});
        try{Ops.transfer(Arrays.asList(one,two),child,true,x->{});fail();}catch(IOException expected){}
        assertTrue(one.isFile());assertTrue(two.isFile());
    }

    @Test public void trashExpiresByMoveDateAndLeavesFoldersLegacyAndChangedFiles()throws Exception{
        SharedPreferences prefs=app.getSharedPreferences("test-bin",0);
        TrashStore store=new TrashStore(prefs);
        File original=create("old","data");assertTrue(original.setLastModified(1000000));
        File moved=store.move(original,()->{});
        File changed=store.move(create("changed","abc"),()->{});
        Files.write(changed.toPath(),new byte[]{1,2,3,4});
        File legacy=store.move(create("legacy","new"),()->{});
        prefs.edit().remove("trash.time:"+legacy.getParentFile().getName()).commit();
        File sub=new File(folder,"sub");assertTrue(sub.mkdir());
        File dir=store.move(sub,()->{});
        long now=System.currentTimeMillis();
        assertEquals(0,store.sweep(now+365*CleanScan.DAY));
        prefs.edit().putInt(TrashStore.DAYS,7).commit();
        assertEquals(0,store.sweep(now+6*CleanScan.DAY));
        assertEquals(1,store.sweep(now+8*CleanScan.DAY));
        assertFalse(moved.exists());assertTrue(changed.exists());assertTrue(legacy.exists());assertTrue(dir.exists());
        assertFalse(prefs.contains("trash:"+moved.getParentFile().getName()));
        assertTrue(TrashStore.expired(20,20+7*CleanScan.DAY,7));
        assertFalse(TrashStore.expired(0,8*CleanScan.DAY,7));
    }

    @Test public void cleanupScheduleIsIndependentFromStorageReport()throws Exception{
        TrashStore bin=new TrashStore(app.getSharedPreferences("settings",0));
        assertTrue(CleanJob.schedule(app,folder,7));bin.schedule(app,30);
        JobScheduler jobs=app.getSystemService(JobScheduler.class);
        assertNotNull(jobs.getPendingJob(TrashStore.JOB));
        bin.schedule(app,0);
        assertNull(jobs.getPendingJob(TrashStore.JOB));assertNotNull(jobs.getPendingJob(CleanJob.ID));
        CleanJob.schedule(app,folder,0);
    }

    @Test public void snapshotsAreLocalToSourceAndRestoreWithoutOverwrite()throws Exception{
        File f=create("draft.txt","previous"),store=new File(app.getNoBackupFilesDir(),"snapshots");
        AutoVersions.beforeEdit(app,f);assertTrue(FileHistory.list(store,f).isEmpty());
        AutoVersions.manual(app,f);
        AutoVersions.editLimit(app,16);AutoVersions.beforeEdit(app,f);
        List<FileHistory.Version> versions=FileHistory.list(store,f);
        assertEquals(2,versions.size());
        assertTrue(FileHistory.list(store,new File(folder,"different/draft.txt")).isEmpty());
        create("draft.txt","current");
        try{FileHistory.restore(versions.get(0),folder,f.getName());fail();}catch(IOException expected){}
        assertEquals("previous",read(FileHistory.restore(versions.get(0),folder,"recovered.txt")));
        Files.write(versions.get(0).file.toPath(),new byte[]{1});
        try{FileHistory.restore(versions.get(0),folder,"bad.txt");fail();}catch(IOException expected){}
        assertFalse(new File(folder,"bad.txt").exists());assertEquals("current",read(f));
    }

    @Test public void photoSearchSeparatesBytesAndVisualMatches()throws Exception{
        create("first.png","identical");create("second.png","identical");create("third.jpg","visually similar");
        create("ignored.txt","identical");
        CleanScan scan=new CleanScan(new CleanScan.Platform(){
            public void progress(int count,String stage){}
            public boolean packageUnknown(String name){return false;}
            public CleanScan.Photo photo(File f){return new CleanScan.Photo(1,100,100,100,110);}
        },System.currentTimeMillis(),Collections.emptySet());
        scan.imagesOnly=true;scan.run(folder,false);
        assertEquals(3,scan.scanned);assertEquals(1,scan.counts[CleanScan.DUP]);
        assertEquals(1,scan.counts[CleanScan.PHOTO]);
        CleanScan.Photo top=new CleanScan.Photo(0,80,80,80,100,new byte[]{100,60});
        assertFalse(top.similar(new CleanScan.Photo(0,80,80,80,100,new byte[]{60,100})));
    }

    @Test public void editingRowsUsesActualRowIdsAndOnlyPublishesANewFile()throws Exception{
        File original=new File(folder,"original.sqlite");
        try(SQLiteDatabase db=SQLiteDatabase.openOrCreateDatabase(original,null)){
            db.execSQL("CREATE TABLE notes(id INTEGER PRIMARY KEY, title TEXT NOT NULL, content BLOB)");
            db.execSQL("INSERT INTO notes VALUES (12,'one',x'0012'),(81,'two',x'3456')");
        }
        byte[] initial=Ops.digest(original);
        CancellationSignal signal=new CancellationSignal();
        try(SqliteBook first=SqliteBook.copy(folder,new FileInputStream(original),signal)){
            SqliteBook.Page page=first.page(0,0,0,0,true,"two",signal);
            assertTrue(page.hasRowId);
            assertEquals(Long.valueOf(81),page.rowIds.get(0));
            assertArrayEquals(new boolean[]{false,true,false},page.editable.get(0));
            String edited="it's a title";
            try(SqliteBook second=first.revise(page,81L,Collections.singletonMap("title",edited),signal)){
                SqliteBook.Page all=second.page(0,0,0,0,false,"",signal);
                assertEquals(edited,all.rows.get(1)[1]);assertEquals("one",all.rows.get(0)[1]);
                try(SqliteBook third=second.revise(all,null,Collections.singletonMap("title","new"),signal)){
                    SqliteBook.Page added=third.page(0,0,0,0,false,"",signal);
                    assertEquals(3,added.rows.size());
                    try(SqliteBook last=third.revise(added,12L,Collections.emptyMap(),signal)){
                        assertEquals(2,last.page(0,0,0,0,false,"",signal).rows.size());
                        assertTrue(last.publish(folder,"result.sqlite").isFile());
                        try{last.publish(folder,original.getName());fail();}catch(IOException expected){}
                    }
                }
            }
        }
        assertArrayEquals(initial,Ops.digest(original));
    }

    @Test public void bookmarksSurviveSortingAndDetectDeletion()throws Exception{
        File original=new File(folder,"keys.sqlite");
        try(SQLiteDatabase db=SQLiteDatabase.openOrCreateDatabase(original,null)){
            db.execSQL("CREATE TABLE pairs(a TEXT,b INTEGER,value TEXT,PRIMARY KEY(a,b))");
            db.execSQL("INSERT INTO pairs VALUES ('A',1,'one'),('A',2,'two')");
        }
        CancellationSignal signal=new CancellationSignal();
        try(SqliteBook book=SqliteBook.copy(folder,new FileInputStream(original),signal)){
            SqliteBook.Page first=book.page(0,0,0,1,false,"",signal);
            SqliteBook.Bookmark mark=new SqliteBook.Bookmark("pairs",first,0);
            SqliteBook.Page reversed=book.page(0,0,0,1,true,"",signal);
            assertEquals(mark.key,reversed.keys.get(1));
            assertTrue(book.lookup(mark,signal).contains("one"));
            try(SqliteBook updated=book.revise(reversed,reversed.rowIds.get(1),Collections.emptyMap(),signal)){
                assertThrows(IOException.class,()->updated.lookup(mark,signal));
            }
        }
    }
    @Test public void sshValidationRequiresProfilePin()throws Exception{
        String pin="SHA256:"+Base64.getEncoder().withoutPadding().encodeToString(new byte[32]);
        assertEquals(2222,SshProfile.address("example.org","2222","user",pin,"/").getPort());
        try{SshProfile.address("example.org","22","user","","/");fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void repeatedParagraphsAfterHundredLines()throws Exception{
        String tail="A\nB\n".repeat(100)+"KEEP";
        String diff=compareText(tail,"B\nA\n".repeat(50)+tail);
        assertFalse(diff,diff.contains("KEEP")||diff.contains("показано начало"));
        assertEquals(100,diff.split("Строка ",-1).length-1);
    }
}
