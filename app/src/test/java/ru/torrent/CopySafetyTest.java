package ru.torrent;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class CopySafetyTest {
    @Test public void caseCollisionRequiresDistinctExportNames()throws Exception{
        List<Selection.Part> parts=Arrays.asList(new Selection.Part(0,"Folder/A.txt",1,0),new Selection.Part(1,"folder/a.txt",1,1));
        Map<String,String> names=CopyPlan.conflicts(parts,"");
        assertEquals("folder/a (2).txt",names.get("folder/a.txt"));
        assertTrue(CopyPlan.conflicts(parts,"01").isEmpty());
        Set<String> seen=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        CopyPlan.validate(seen,"Folder/A.txt","Folder/A.txt");
        assertThrows(IOException.class,()->CopyPlan.validate(seen,"folder/a.txt","folder/a.txt"));
        CopyPlan.validate(seen,"folder/a.txt",names.get("folder/a.txt"));
    }
    @Test public void cleanupLeavesSecondJobAndItsSharedFile()throws Exception{
        Jobs jobs=new Jobs(RuntimeEnvironment.getApplication());
        String one="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",two="bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
        for(String id:new String[]{one,two}){
            Jobs.Item item=new Jobs.Item(new Engine.Meta(id,"demo",1,1,null));
            item.done=true;item.destination="content://demo/tree/shared";jobs.save(item);
            assertTrue(Jobs.child(jobs.downloads,id).mkdir());
        }
        File first=new File(jobs.downloads,one+"/sample"),second=new File(jobs.downloads,two+"/sample");
        Files.write(first.toPath(),new byte[]{8});Files.createLink(second.toPath(),first.toPath());
        jobs.forget(one,true);
        assertNull(jobs.get(one));assertNotNull(jobs.get(two));assertFalse(first.exists());
        assertArrayEquals(new byte[]{8},Files.readAllBytes(second.toPath()));
    }
}
