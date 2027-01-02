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
public final class OfflineScreen414 {

    private void verify(String id, String source, String target, String text, String expected) throws Exception {
        Context c=RuntimeEnvironment.getApplication();
        assertTrue(Engine46.prefs(c).edit().clear()
                .putString("from",source).putString("to",target).putString("engine",Engine46.AUTO)
                .putString(Bilingual495.KEY,Bilingual495.AUTO).commit());
        assertTrue(Neural48.present(c));
        Intent intent=new Intent(c,TranslatorActivity.class).putExtra("text",text);
        try(ActivityController<TranslatorActivity> act=Robolectric.buildActivity(TranslatorActivity.class,intent).setup()){
            View root=act.get().findViewById(android.R.id.content);
            assertNull(find(root,expected));
            assertTrue(find(root,"Перевести").performClick());
            for(int k=0;k<3000 && find(root,expected)==null;k++){
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                Thread.sleep(20);
            }
            shot(root,"offline414-"+id);
            assertNotNull(id+": "+expected,find(root,expected));
            assertFalse(Engine46.prefs(c).contains("history"));
        }
    }
    @Test public void exampleX01() throws Exception {
        verify("X01", "ru", "en", "У нас на кухне окно выходит во двор.", "We've got a window in the kitchen facing the yard.");
    }
    @Test public void exampleX04() throws Exception {
        verify("X04", "ru", "en", "Можно обменять эти туфли, если я потеряла чек?", "Can I exchange these shoes if I lost the receipt?");
    }
    @Test public void exampleX05() throws Exception {
        verify("X05", "ru", "en", "Давай сядем в тени, на солнце слишком жарко.", "Let's sit in the shade. It's too hot in the sun.");
    }
    @Test public void exampleX10() throws Exception {
        verify("X10", "en", "ru", "If the soup is too thick, add a little water.", "Если суп слишком густой, добавьте немного воды.");
    }
    @Test public void exampleX13() throws Exception {
        verify("X13", "en", "de", "Could you tell me where to get off for the zoo?", "Können Sie mir sagen, wo ich aussteigen muss, um zum Zoo zu kommen?");
    }
    @Test public void exampleX14() throws Exception {
        verify("X14", "en", "de", "My son has trouble falling asleep when it's still light outside.", "Mein Sohn schläft schwer ein, wenn es draußen noch hell ist.");
    }
}
