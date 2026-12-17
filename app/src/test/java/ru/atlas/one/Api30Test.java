package ru.atlas.one;
import org.robolectric.annotation.*;
@Config(sdk=30)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class Api30Test extends OneTest {
    @org.junit.Test public void sdk() {
        org.junit.Assert.assertEquals(30,android.os.Build.VERSION.SDK_INT);
        System.out.println("Android API 30");
    }
}
