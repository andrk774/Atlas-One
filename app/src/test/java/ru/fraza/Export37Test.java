package ru.fraza;
import org.json.JSONArray;
import org.junit.Test;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class Export37Test {
    @Test public void noSourceOrExtraColumns(){
        assertEquals("A B\tпример\tАбзац 5",Main.tsv(new JSONArray().put("A\tB").put("пример\n").put(50).put("").put("content://private").put(4)));
    }
}
