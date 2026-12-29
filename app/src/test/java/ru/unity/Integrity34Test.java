package ru.unity;
import org.junit.*;
import java.io.IOException;
import static org.junit.Assert.*;
public class Integrity34Test {
    @Test public void mismatchedPdb()throws Exception{
        byte[] data="class Test {}".getBytes("UTF-8");
        PortableSources.Reference ref=new PortableSources.Reference("test.cs","SHA-256",java.security.MessageDigest.getInstance("SHA-256").digest(data));
        assertArrayEquals(data,ref.verify(data));data[2]^=1;
        assertThrows(IOException.class,()->ref.verify(data));
    }
    @Test public void uvRange(){
        assertTrue(SceneView.outside(-.01f,.8f));
        assertTrue(SceneView.outside(1.005f,.8f));
        assertFalse(SceneView.outside(0,1));
    }

    @Test public void titleDoesNotSplitUnicodeLetter(){
        String prefix="a".repeat(71);
        assertEquals(prefix,UnityExport.safe(prefix+"\uD801\uDC00"));
    }
}
