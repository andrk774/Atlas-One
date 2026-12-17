package ru.atlas.one;
import org.robolectric.annotation.*;
@Config(sdk=27)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class Api27Test extends OneTest {
    @org.junit.Test public void sdk() {
        org.junit.Assert.assertEquals(27,android.os.Build.VERSION.SDK_INT);
        System.out.println("Android API 27");
    }
}
