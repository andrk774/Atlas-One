package ru.paket;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import java.util.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class FeedbackTest{
    @Test public void explain(){
        assertTrue(InstallResult.explain(5).contains("подпись"));
        assertTrue(InstallResult.explain(6).contains("места"));
        for(int i=1;i<=10;i++)assertNotEquals(InstallResult.explain(0),InstallResult.explain(i));
    }
    @Test public void journal(){
        android.content.Context c=RuntimeEnvironment.getApplication();
        InstallResult.log(c,"первая");InstallResult.log(c,"вторая");
        String value=c.getSharedPreferences("journal",0).getString("log","");
        assertTrue(value.contains("вторая")&&value.indexOf("вторая")<value.indexOf("первая"));
        InstallResult.log(c,new String(new char[34000]).replace('\0','а'));
        assertEquals(32000,c.getSharedPreferences("journal",0).getString("log","").length());
    }
    @Test public void density(){
        Toc t=new Toc(28,320,Arrays.asList("x86"),Arrays.asList("ru"));
        assertTrue(t.better(320,240));assertFalse(t.better(240,320));
        assertFalse(t.better(480,320));assertTrue(t.better(320,480));
    }
}
