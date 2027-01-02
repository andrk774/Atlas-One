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
public final class OfflineScreen418 {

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
            shot(root,"offline418-"+id);
            assertNotNull(id+": "+expected,find(root,expected));
            assertFalse(Engine46.prefs(c).contains("history"));
        }
    }
    @Test public void exampleJ02() throws Exception {
        verify("J02", "ru", "en", "Если будешь проходить мимо аптеки, купи мне пластырь.", "If you walk past the pharmacy, buy me an adhesive bandage.");
    }
    @Test public void exampleJ03() throws Exception {
        verify("J03", "ru", "en", "У нас на кухне опять капает из крана.", "Our tap in the kitchen is dripping again.");
    }
    @Test public void exampleJ05() throws Exception {
        verify("J05", "ru", "en", "Давай выйдем пораньше, а то опять опоздаем на электричку.", "Let's leave a little earlier, or we'll miss the commuter train again.");
    }
    @Test public void exampleJ06() throws Exception {
        verify("J06", "ru", "en", "Мне больше понравился тот свитер, который ты примеряла первым.", "I preferred the sweater you tried on first.");
    }
    @Test public void exampleJ11() throws Exception {
        verify("J11", "en", "ru", "My sister finally found a place close to work.", "Моя сестра наконец-то нашла жильё рядом с работой.");
    }
    @Test public void exampleJ12() throws Exception {
        verify("J12", "en", "ru", "Do I need to print the tickets or is my phone enough?", "Мне нужно распечатать билеты или достаточно моего телефона?");
    }
    @Test public void exampleJ16() throws Exception {
        verify("J16", "de", "en", "Ich hätte gern noch ein Glas Wasser ohne Kohlensäure.", "I'd like another glass of still water.");
    }
}
