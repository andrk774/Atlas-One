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
public final class OfflineScreen415 {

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
            shot(root,"offline415-"+id);
            assertNotNull(id+": "+expected,find(root,expected));
            assertFalse(Engine46.prefs(c).contains("history"));
        }
    }
    @Test public void exampleZ01() throws Exception {
        verify("Z01", "ru", "en", "Давай встретимся у входа в парк после обеда.", "Let's meet at the park entrance after lunch.");
    }
    @Test public void exampleZ04() throws Exception {
        verify("Z04", "ru", "en", "В воскресенье мы всей семьёй поедем к бабушке.", "Our whole family will go to Grandma's house on Sunday.");
    }
    @Test public void exampleZ11() throws Exception {
        verify("Z11", "en", "ru", "Will you be home in time for dinner?", "Ты успеешь домой к ужину?");
    }
    @Test public void exampleZ12() throws Exception {
        verify("Z12", "en", "ru", "That café across the street makes great sandwiches.", "В кафе через дорогу делают отличные сэндвичи.");
    }
    @Test public void exampleN02() throws Exception {
        verify("N02", "ru", "en", "Ты можешь забрать мою посылку с почты после работы?", "Can you pick up my package from the post office after work?");
    }
    @Test public void exampleN03() throws Exception {
        verify("N03", "ru", "en", "Вчера из-за сильного дождя мы весь вечер играли в карты.", "Yesterday, because of the heavy rain, we played cards all evening.");
    }
    @Test public void exampleN06() throws Exception {
        verify("N06", "ru", "en", "Сколько времени занимает поездка на автобусе до вокзала?", "How long does it take to get to the train station by bus?");
    }
    @Test public void exampleN08() throws Exception {
        verify("N08", "en", "ru", "The dentist can see you at ten on Thursday.", "Стоматолог может принять вас в десять в четверг.");
    }
    @Test public void exampleN09() throws Exception {
        verify("N09", "en", "ru", "I can't find the receipt for these shoes.", "Я не могу найти чек на эти туфли.");
    }
    @Test public void exampleN13() throws Exception {
        verify("N13", "en", "de", "Let's meet outside the cinema half an hour before the film starts.", "Treffen wir uns eine halbe Stunde vor Filmbeginn vor dem Kino.");
    }
    @Test public void exampleN24() throws Exception {
        verify("N24", "es", "en", "La mesa del fondo está reservada para seis personas.", "The table at the back is reserved for six people.");
    }
}
