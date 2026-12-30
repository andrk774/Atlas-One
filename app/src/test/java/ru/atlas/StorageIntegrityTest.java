package ru.atlas;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import org.junit.*;
import static org.junit.Assert.*;

public class StorageIntegrityTest {
    File root;
    @Before public void setup()throws Exception{root=Files.createTempDirectory("atlas-integrity").toFile();}
    @After public void clean(){Ops.discard(root);}
    File file(String name,String data)throws Exception{
        return Files.write(new File(root,name).toPath(),data.getBytes("UTF-8")).toFile();
    }
    @Test public void folderBackupRestoresHiddenFilesButSkipsTrashAndInvalidNames()throws Exception{
        File folder=new File(root,"docs"),restored=new File(root,"restored");
        assertTrue(new File(folder,".AtlasTrash/record").mkdirs());
        file("docs/.AtlasTrash/record/old.txt","deleted");
        file("docs/.notes","keep");
        file("docs/bad\nname","invalid");
        BackupPlan plan=new BackupPlan();
        plan.add(folder,folder.getName(),0);
        assertEquals(1,plan.files);
        assertEquals(2,plan.skipped.size());
        assertTrue(plan.skipped.contains("docs/.AtlasTrash"));
        assertTrue(plan.skipped.contains("docs/bad\nname"));
        File zip=plan.write(new File(root,"copy.zip"),name->{});
        Packs.unpack(zip,restored,null,null,name->{});
        assertEquals("keep",Files.readString(new File(restored,"docs/.notes").toPath()));
        assertEquals(1,Ops.list(new File(restored,"docs")).length);
    }
    @Test public void losingPublishedVolumeLeavesEverySource()throws Exception{
        File source=new File(root,"source"),dest=new File(root,"copy");assertTrue(source.mkdir());
        file("source/a","A");file("source/b","B");
        assertThrows(IOException.class,()->Ops.staged(source,dest,true,phase->{
            if(phase.startsWith("Сверка"))Ops.discard(dest);
        },new byte[8192]));
        assertEquals(2,Ops.list(source).length);
        Ops.staged(source,dest,true,n->{},new byte[8192]);
        assertFalse(source.exists());assertEquals(2,Ops.list(dest).length);
    }
    @Test public void publishedCorruptionKeepsOriginal()throws Exception{
        File src=file("old","abcdef"),dst=new File(root,"new");
        assertThrows(IOException.class,()->Ops.staged(src,dst,true,phase->{
            if(dst.exists())Files.write(dst.toPath(),"abCdef".getBytes());
        },new byte[4096]));
        assertEquals("abcdef",Files.readString(src.toPath()));
    }
    @Test public void recheckIdentifiesChangedAddedAndMissingTarget(){
        File f=new File("name");
        Map<File,String> original=Collections.singletonMap(f,"id hash");
        assertNull(Sync.firstChange(original,original));
        assertEquals(f,Sync.firstChange(original,Collections.singletonMap(f,"id new")));
        assertEquals(f,Sync.firstChange(original,Collections.emptyMap()));
        assertEquals(f,Sync.firstChange(Collections.emptyMap(),original));
    }
    @Test public void twoRestoresKeepBothContents()throws Exception{
        Ops.move(file("first","one"),TrashStore.restoreTarget(root,"note.txt"));
        Ops.move(file("second","two"),TrashStore.restoreTarget(root,"note.txt"));
        assertEquals("one",Files.readString(new File(root,"note.txt").toPath()));
        assertEquals("two",Files.readString(new File(root,"note (2).txt").toPath()));
    }
    @Test public void editedCopyUsesAllOriginalPagesWhenDiskChanged()throws Exception{
        String text="a".repeat(TextDocument.PAGE)+"last";
        File original=file("orig",text),frozen=file("baseline",text);
        try(TextDocument doc=new TextDocument(frozen,root,false)){
            doc.put(0,"edited");long time=original.lastModified();
            file("orig",text.replace("last","else"));assertTrue(original.setLastModified(time));
            assertThrows(TextDocument.Conflict.class,()->doc.publish(original,true));
            File copy=new File(root,"copy");doc.publish(copy,false);
            assertEquals("editedlast",Files.readString(copy.toPath()));
            assertTrue(Files.readString(original.toPath()).endsWith("else"));
        }
    }
    @Test public void visibleLineEndings(){
        assertEquals("a·⇥␍␊\nb␍\nc␊\n",TextDocument.visible("a \t\r\nb\rc\n"));
    }
}
