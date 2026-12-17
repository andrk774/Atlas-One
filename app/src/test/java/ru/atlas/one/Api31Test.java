package ru.atlas.one;
import org.robolectric.annotation.*;
@Config(sdk=31)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class Api31Test extends OneTest {
    @org.junit.Test public void sdk() {
        org.junit.Assert.assertEquals(31,android.os.Build.VERSION.SDK_INT);
        System.out.println("Android API 31");
    }
}
