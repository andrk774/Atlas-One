package ru.paket;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class Report32Test {
    @Test public void escape(){
        String html=Main.html("one <script>two</script> /storage/emulated/0/test.apk content://test/path");
        assertTrue(html.contains("&lt;script&gt;"));assertFalse(html.contains("<script>"));
        assertFalse(html.contains("test.apk"));assertFalse(html.contains("content://"));
    }
}
