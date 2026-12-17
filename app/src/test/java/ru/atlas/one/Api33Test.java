package ru.atlas.one;
import org.robolectric.annotation.*;
@Config(sdk=33)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class Api33Test extends OneTest {
    @org.junit.Test public void sdk() {
        org.junit.Assert.assertEquals(33,android.os.Build.VERSION.SDK_INT);
        System.out.println("Android API 33");
    }
}
