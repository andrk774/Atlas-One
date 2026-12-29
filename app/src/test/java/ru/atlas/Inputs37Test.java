package ru.atlas;

import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class Inputs37Test {
    @Test public void onlyCurrentUsbTicket(){
        assertTrue(FlipperActivity.matchesTicket("a","a"));
        assertFalse(FlipperActivity.matchesTicket("a","b"));
        assertFalse(FlipperActivity.matchesTicket("b",null));
        assertFalse(FlipperActivity.matchesTicket(null,null));
    }
    @Test public void pasteNeverIncludesEnter(){
        assertEquals("строка  2   ",SshTab.clipboardLine("строка\r\n2\u001b\u202e\u2028"));
        assertEquals("",SshTab.clipboardLine(new String(new char[4097])));
        assertEquals("",SshTab.clipboardLine(null));
    }

    @Test public void fullHexPreviewRoundTripsAndRejectsOverrun()throws Exception{
        byte[] raw=new byte[65536];new java.util.Random(2).nextBytes(raw);
        java.io.File file=java.io.File.createTempFile("hex", ".dat");
        try{
            java.nio.file.Files.write(file.toPath(),raw);
            String shown=Tools.hexString(file);
            assertArrayEquals(raw,Tools.hexBytes(shown));
            assertArrayEquals(new byte[]{0,-1},Tools.hexBytes("00\nff"));
            assertThrows(java.io.IOException.class,()->Tools.hexBytes(shown+"00"));
            assertThrows(java.io.IOException.class,()->Tools.hexBytes("0F1"));
            assertThrows(java.io.IOException.class,()->Tools.hexBytes("GG"));
        }finally{file.delete();}
    }
}
