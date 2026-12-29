package ru.fraza.translate;

import android.content.*;
import android.os.Looper;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import static ru.fraza.translate.Translator46Test.*;

/** Host JNI + full resource APK. No cloud provider, model cache or canned glossary entry. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w392dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class EmbeddedScreen48 {
    @Test public void translateFromFreshScreen()throws Exception {
        Context c=RuntimeEnvironment.getApplication();
        Engine46.prefs(c).edit().clear().commit();
        assertTrue(Neural48.present(c));
        String input="The children are reading a book in the garden.";
        assertFalse(Offline47.load(c,"en","ru").contains(input));
        Intent i=new Intent(c,TranslatorActivity.class).putExtra("text",input);
        try(ActivityController<TranslatorActivity> act=Robolectric.buildActivity(TranslatorActivity.class,i).setup()){
            View root=act.get().findViewById(android.R.id.content);
            find(root,"Перевести").performClick();
            for(int k=0;k<1500&&find(root,"Дети читают книгу в саду.")==null;k++){
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                Thread.sleep(20);
            }
            shot(root,"neural48");
            assertNotNull(find(root,"Дети читают книгу в саду."));
            assertFalse(Engine46.prefs(c).contains("history"));
        }
    }
}
