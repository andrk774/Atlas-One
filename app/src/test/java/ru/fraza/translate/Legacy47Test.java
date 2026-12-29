package ru.fraza.translate;

import android.content.Context;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,28})
public final class Legacy47Test {
    @Test public void noProviderOrModelBeforeFirstOfflineLookup()throws Exception{
        Context app=RuntimeEnvironment.getApplication();
        assertEquals(233,Engine46.languages(app).size());
        assertTrue(Cloud46.providers(app).isEmpty());
        Engine46.Plan p=Engine46.plan(app,Arrays.asList("Где аптека?","Вода"),"ru","es",Offline47.ID);
        assertFalse(p.remote());
        assertEquals(Arrays.asList("¿Dónde está la farmacia?","agua"),Engine46.run(app,p,false,n->{}));
        assertEquals("вода",Offline47.load(app,"ja","ru").translate("水").text);
    }
}
