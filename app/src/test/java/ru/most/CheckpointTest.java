package ru.most;
import java.io.*;
import java.nio.file.Files;
import org.junit.Test;
import static org.junit.Assert.*;
public class CheckpointTest {
    @Test public void checkpointRejectsChangedPrefixAndOtherTransfer()throws Exception{
        File f=File.createTempFile("atlas-",".bin");
        try{
            Files.write(f.toPath(),new byte[]{1,2,3,4});
            String tag=Main.digest(f);
            Files.write(f.toPath(),new byte[]{1,2});
            String checkpoint=Main.checkpoint(f,tag);
            assertTrue(Main.validCheckpoint(f,tag,checkpoint));
            assertFalse(Main.validCheckpoint(f,Main.digest(f),checkpoint));
            Files.write(f.toPath(),new byte[]{1,3});
            assertFalse(Main.validCheckpoint(f,tag,checkpoint));
            Files.write(f.toPath(),new byte[]{1,2,3,4});
            assertTrue(Main.validCheckpoint(f,tag,""));
        }finally{f.delete();}
    }

    @Test public void completeFileSurvivesCorruptAndCancelledReplacements()throws Exception{
        File old=File.createTempFile("previous-",".zip"),next=File.createTempFile("receiving-",".part");
        try{
            Files.write(old.toPath(),new byte[]{9,8});Files.write(next.toPath(),new byte[]{1,2,3,4});
            String hash=Main.digest(next);
            Files.write(next.toPath(),new byte[]{1,2});
            try{Main.publishVerified(next,old,hash,()->true);fail();}catch(IOException ok){}
            assertArrayEquals(new byte[]{9,8},Files.readAllBytes(old.toPath()));
            Files.write(next.toPath(),new byte[]{1,2,3,4});
            try{Main.publishVerified(next,old,hash,()->false);fail();}catch(InterruptedIOException ok){}
            assertArrayEquals(new byte[]{9,8},Files.readAllBytes(old.toPath()));
            Main.publishVerified(next,old,hash,()->true);
            assertEquals(hash,Main.digest(old));
        }finally{old.delete();next.delete();}
    }
}
