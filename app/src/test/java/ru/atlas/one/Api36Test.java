package ru.atlas.one;
import org.robolectric.annotation.*;
@Config(sdk=36)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class Api36Test extends OneTest {
    @org.junit.Test public void sdk() {
        org.junit.Assert.assertEquals(36,android.os.Build.VERSION.SDK_INT);
        System.out.println("Android API 36");
    }
}
