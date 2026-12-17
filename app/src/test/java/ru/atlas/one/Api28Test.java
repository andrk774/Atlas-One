package ru.atlas.one;
import org.robolectric.annotation.*;
@Config(sdk=28)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class Api28Test extends OneTest {
    @org.junit.Test public void sdk() {
        org.junit.Assert.assertEquals(28,android.os.Build.VERSION.SDK_INT);
        System.out.println("Android API 28");
    }
}
