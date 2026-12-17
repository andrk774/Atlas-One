package ru.atlas.one;
import org.robolectric.annotation.*;
@Config(sdk=26)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class Api26Test extends OneTest {
    @org.junit.Test public void sdk() {
        org.junit.Assert.assertEquals(26,android.os.Build.VERSION.SDK_INT);
        System.out.println("Android API 26");
    }
}
