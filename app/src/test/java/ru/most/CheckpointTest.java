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
}
