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
public final class OfflineScreen413 {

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
            shot(root,"offline413-"+id);
            assertNotNull(id+": "+expected,find(root,expected));
            assertFalse(Engine46.prefs(c).contains("history"));
        }
    }
    @Test public void exampleU02() throws Exception {
        verify("U02", "ru", "en", "Как думаешь, бабушке понравится такой подарок?", "Do you think Grandma will like this kind of present?");
    }
    @Test public void exampleU08() throws Exception {
        verify("U08", "en", "ru", "How much flour do we need for twelve pancakes?", "Сколько муки нам нужно на двенадцать блинчиков?");
    }
    @Test public void exampleU11() throws Exception {
        verify("U11", "en", "ru", "My brother has been taking piano lessons since September.", "Мой брат берёт уроки фортепиано с сентября.");
    }
    @Test public void exampleU16() throws Exception {
        verify("U16", "de", "en", "Weißt du, ob man hier sein Auto über Nacht stehen lassen darf?", "Do you know if you're allowed to park your car here overnight?");
    }
    @Test public void exampleU22() throws Exception {
        verify("U22", "en", "fr", "My glasses keep fogging up when I wear a mask.", "Mes lunettes ne cessent de s'embuer quand je porte un masque.");
    }
    @Test public void exampleU24() throws Exception {
        verify("U24", "fr", "en", "Tu veux que je passe te chercher vers huit heures ?", "Do you want me to pick you up around eight?");
    }
}
