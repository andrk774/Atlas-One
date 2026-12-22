package ru.paket;
import static org.junit.Assert.*;
import org.junit.Test;
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner.class)
@org.robolectric.annotation.Config(sdk=35)
public class Permissions33Test {
    @Test public void onlyNewSensitive(){
        String cam="android.permission.CAMERA";
        String text=Main.permissionNotes(new String[]{cam},new String[]{cam,"android.permission.RECORD_AUDIO","fake.permission.CAMERA"});
        assertTrue(text.contains("микрофона"));assertFalse(text.contains("CAMERA"));
        assertEquals("",Main.permissionNotes(null,null));
    }
}
