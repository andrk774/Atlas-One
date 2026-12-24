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
}
