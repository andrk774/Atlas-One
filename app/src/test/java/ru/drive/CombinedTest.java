package ru.drive;

import android.content.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static ru.drive.Library.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class CombinedTest {
    @Test public void carSourcesRequireIndependentOptIn() throws Exception {
        Context c=RuntimeEnvironment.getApplication();
        cards(c).edit().putString("card.1","[\"one\",\"один\"]").commit();
        assertFalse(data(c).contains("card.1"));
        assertTrue(read(c).isEmpty());
        settings(c).edit().putBoolean("publish.reader",true).commit();
        assertTrue(read(c).isEmpty());
        settings(c).edit().putBoolean("publish.fraza",true).commit();
        assertEquals(1,read(c).size());assertEquals(LESSON,read(c).get(0).group);
        c.getSharedPreferences("account",0).edit().putInt("profile",1).commit();
        assertTrue(read(c).isEmpty());
        c.getSharedPreferences("account",0).edit().putInt("profile",0).commit();
        assertEquals(1,read(c).size());
        c.getSharedPreferences("library",0).edit().putString("pin","set").commit();
        assertFalse(allowed(c));assertTrue(read(c).isEmpty());
    }
}
