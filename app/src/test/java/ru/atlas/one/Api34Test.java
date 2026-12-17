package ru.atlas.one;
import org.robolectric.annotation.*;
@Config(sdk=34)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class Api34Test extends OneTest {
    @org.junit.Test public void sdk() {
        org.junit.Assert.assertEquals(34,android.os.Build.VERSION.SDK_INT);
        System.out.println("Android API 34");
    }
}
