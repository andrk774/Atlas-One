package ru.kadr;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import java.io.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class TitleTest {
    @Test public void titleBuffer()throws Exception{
        File output=new File(RuntimeEnvironment.getApplication().getCacheDir(),"sample.rgba");
        Timeline.bitmap(output,"Проверка / Атлас",320,80);
        assertEquals(320*80*4,output.length());
    }
}
