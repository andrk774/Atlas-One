package ru.atlas;
import java.io.*;
import java.nio.file.Files;
import java.util.Collections;
import static org.junit.Assert.*;
import org.junit.Test;
public class SpaceTest {
    @Test public void lowSpaceDuringCopyAndSave()throws Exception{
        File dir=Files.createTempDirectory("space").toFile(),source=new File(dir,"text"),to=new File(dir,"to");assertTrue(to.mkdir());
        byte[] data=new byte[102400];java.util.Arrays.fill(data,(byte)'a');Files.write(source.toPath(),data);
        Ops.meter.set(n->{throw new IOException("ENOSPC");});
        try{
            try{Ops.transfer(Collections.singletonList(source),to,false,text->{});fail();}catch(IOException e){assertEquals("ENOSPC",e.getMessage());}
            assertEquals(0,to.list().length);assertArrayEquals(data,Files.readAllBytes(source.toPath()));
            try(TextDocument editor=new TextDocument(source,dir,false)){
                editor.put(0,"new");
                try{editor.save();fail();}catch(IOException e){assertEquals("ENOSPC",e.getMessage());}
                assertArrayEquals(data,Files.readAllBytes(source.toPath()));
                Ops.meter.remove();editor.save();
            }
            assertEquals('n',Files.readAllBytes(source.toPath())[0]);
            Ops.transfer(Collections.singletonList(source),to,false,text->{});
            Ops.verify(source,new File(to,"text"));
        }finally{Ops.meter.remove();Ops.discard(dir);}
    }
}
