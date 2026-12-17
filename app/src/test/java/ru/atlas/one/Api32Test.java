package ru.atlas.one;
import org.robolectric.annotation.*;
@Config(sdk=32)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class Api32Test extends OneTest {
    @org.junit.Test public void sdk() {
        org.junit.Assert.assertEquals(32,android.os.Build.VERSION.SDK_INT);
        System.out.println("Android API 32");
    }
}
