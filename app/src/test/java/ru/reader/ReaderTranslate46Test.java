package ru.reader;

import android.content.Intent;
import android.os.Looper;
import org.junit.Test;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class ReaderTranslate46Test {
    @Test public void translateSelectionKeepsPageAndStyle()throws Exception{
        try(ActivityController<Main> c=Robolectric.buildActivity(Main.class).setup()){
            Main a=c.get();a.rows=new String[]{"First","Second sentence"};a.loaded="content://reader/example";
            a.pos=1;a.bookKey=BookPosition.key(a.rows);a.prefs.edit().putString("doc",a.loaded).apply();a.render();
            float size=a.content.getTextSize();
            a.translateRange(7,15,true);
            Intent i=Shadows.shadowOf(a).getNextStartedActivity();
            assertNotNull(i);assertEquals("ru.fraza.translate.TranslatorActivity",i.getComponent().getClassName());
            c.pause().resume();Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(1,a.pos);assertEquals("Second sentence",a.content.getText().toString());
            assertEquals(size,a.content.getTextSize(),0f);assertEquals(7,a.content.getSelectionStart());assertEquals(15,a.content.getSelectionEnd());
            a.translateRange(-1,15,true);a.translateRange(8,1000,true);assertNull(Shadows.shadowOf(a).getNextStartedActivity());
        }
    }
}
