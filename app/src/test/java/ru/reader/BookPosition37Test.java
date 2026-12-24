package ru.reader;

import android.content.SharedPreferences;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class BookPosition37Test {
    private SharedPreferences prefs(){return RuntimeEnvironment.getApplication().getSharedPreferences("reader-pos",0);}
    @Test public void movesAndReplacements()throws Exception{
        String key=BookPosition.key(new String[]{"Глава","Луна","Ночь"});
        String other=BookPosition.key(new String[]{"Глава","Лу","наНочь"});
        assertNotEquals(key,other);
        BookPosition.save(prefs(),"content://first",key,2);
        assertEquals(2,BookPosition.read(prefs(),"content://second",key,-1,3));
        assertEquals(0,BookPosition.read(prefs(),"content://first",other,-1,3));
        assertEquals(1,BookPosition.read(prefs(),"content://first",key,1,3));
        assertFalse(prefs().getAll().toString().contains("Луна"));
    }
    @Test public void legacyClamp()throws Exception{
        prefs().edit().putInt("content://old",200).apply();
        String key=BookPosition.key(new String[]{"A","B"});
        assertEquals(1,BookPosition.read(prefs(),"content://old",key,-1,2));
    }
}
