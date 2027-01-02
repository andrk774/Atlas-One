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
public final class OfflineScreen417 {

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
            shot(root,"offline417-"+id);
            assertNotNull(id+": "+expected,find(root,expected));
            assertFalse(Engine46.prefs(c).contains("history"));
        }
    }
    @Test public void exampleF02() throws Exception {
        verify("F02", "ru", "en", "Ты не помнишь, куда я положила запасные ключи от дачи?", "Do you remember where I put my spare keys to the cottage?");
    }
    @Test public void exampleF04() throws Exception {
        verify("F04", "ru", "en", "Можешь по дороге домой забрать мой пиджак из химчистки?", "Can you pick up my jacket from the dry cleaner's on the way home?");
    }
    @Test public void exampleF05() throws Exception {
        verify("F05", "ru", "en", "На кухне опять капает кран, хотя вчера его починили.", "The faucet is dripping in the kitchen again, although it was repaired yesterday.");
    }
    @Test public void exampleF06() throws Exception {
        verify("F06", "ru", "en", "Давай перенесём созвон на пятницу, у меня сегодня сел голос.", "Let's move the call to Friday because I lost my voice today.");
    }
    @Test public void exampleF09() throws Exception {
        verify("F09", "en", "ru", "The downstairs neighbors are moving out at the end of May.", "Соседи снизу съезжают в конце мая.");
    }
    @Test public void exampleF10() throws Exception {
        verify("F10", "en", "ru", "Did you ever hear back from the guy selling the bike?", "Ты в итоге получил ответ от парня, продающего велосипед?");
    }
    @Test public void exampleF12() throws Exception {
        verify("F12", "en", "ru", "We’re down to our last roll of paper towels.", "У нас остался последний рулон бумажных полотенец.");
    }
    @Test public void exampleG02() throws Exception {
        verify("G02", "ru", "en", "Давай встретимся у выхода из метро, там потише.", "Let's meet at the subway exit because it's quieter there.");
    }
    @Test public void exampleG04() throws Exception {
        verify("G04", "ru", "en", "Машину починят только к пятнице, так что поедем на автобусе.", "The car won't be fixed until Friday, so we're gonna take the bus.");
    }
    @Test public void exampleG05() throws Exception {
        verify("G05", "ru", "en", "Можно мне кофе с собой и ещё одну такую булочку?", "Can I have a coffee to go and one more of these buns?");
    }
    @Test public void exampleG06() throws Exception {
        verify("G06", "ru", "en", "Я бы с удовольствием остался, но мне ещё детей забирать.", "I'd love to stay, but I still have to pick up the kids.");
    }
    @Test public void exampleG07() throws Exception {
        verify("G07", "en", "ru", "Can you turn the music down a bit while I'm on the phone?", "Можешь немного убавить музыку, пока я говорю по телефону?");
    }
    @Test public void exampleG09() throws Exception {
        verify("G09", "en", "ru", "I'll drop off your jacket on my way to work tomorrow.", "Я завтра завезу твою куртку по пути на работу.");
    }
    @Test public void exampleG10() throws Exception {
        verify("G10", "en", "ru", "Did you manage to get a table for six?", "Тебе удалось найти столик на шестерых?");
    }
    @Test public void exampleG12() throws Exception {
        verify("G12", "en", "ru", "Let's wait until the rain lets up before we head out.", "Давай подождём, пока дождь не утихнет, и тогда выйдем.");
    }
    @Test public void exampleG24() throws Exception {
        verify("G24", "es", "en", "Se me olvidó poner el despertador y me quedé dormido.", "I forgot to set the alarm and overslept.");
    }
    @Test public void exampleH01() throws Exception {
        verify("H01", "ru", "en", "Я заеду за тобой минут через двадцать, ладно?", "I'll pick you up in about 20 minutes, okay?");
    }
    @Test public void exampleH02() throws Exception {
        verify("H02", "ru", "en", "У нас ещё есть молоко или взять по дороге?", "Do we have any more milk, or should I pick some up on the way?");
    }
    @Test public void exampleH03() throws Exception {
        verify("H03", "ru", "en", "Что-то я никак не могу найти второй наушник.", "I can't seem to find the other earbud.");
    }
    @Test public void exampleH06() throws Exception {
        verify("H06", "ru", "en", "Ты не помнишь, во сколько завтра открывается почта?", "Do you remember what time the post office opens tomorrow?");
    }
    @Test public void exampleH12() throws Exception {
        verify("H12", "en", "ru", "We might as well walk since it's stopped raining.", "Мы могли бы пойти пешком, раз дождь прекратился.");
    }
    @Test public void exampleH13() throws Exception {
        verify("H13", "en", "de", "Can you let me know when you get home?", "Kannst du mir Bescheid sagen, wenn du nach Hause kommst?");
    }
    @Test public void exampleH19() throws Exception {
        verify("H19", "fr", "en", "Tu peux passer prendre du pain en rentrant ?", "Can you pick up some bread on the way home?");
    }
    @Test public void exampleH21() throws Exception {
        verify("H21", "en", "es", "I'll call you back as soon as I get off work.", "Te devolveré la llamada en cuanto termine de trabajar.");
    }
    @Test public void exampleH24() throws Exception {
        verify("H24", "es", "en", "¿Te viene mejor por la mañana o por la tarde?", "Would the morning or the afternoon work better for you?");
    }
}
