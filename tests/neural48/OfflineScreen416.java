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
public final class OfflineScreen416 {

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
            shot(root,"offline416-"+id);
            assertNotNull(id+": "+expected,find(root,expected));
            assertFalse(Engine46.prefs(c).contains("history"));
        }
    }
    @Test public void exampleQ04() throws Exception {
        verify("Q04", "ru", "en", "В этом супе есть орехи или молочные продукты?", "Are there any nuts or dairy in this soup?");
    }
    @Test public void exampleQ06() throws Exception {
        verify("Q06", "ru", "en", "Ты не мог бы полить цветы, пока я в отпуске?", "Could you water the flowers while I'm on vacation?");
    }
    @Test public void exampleQ07() throws Exception {
        verify("Q07", "en", "ru", "The washing machine makes a strange noise during the spin cycle.", "Стиральная машина издает странный шум во время отжима.");
    }
    @Test public void exampleQ10() throws Exception {
        verify("Q10", "en", "ru", "Please send me the photos from yesterday's hike.", "Пожалуйста, отправьте мне фотографии из вчерашнего похода.");
    }
    @Test public void exampleQ12() throws Exception {
        verify("Q12", "en", "ru", "The rent includes heating but doesn't cover electricity.", "Арендная плата включает отопление, но не покрывает расходы на электричество.");
    }
    @Test public void exampleQ16() throws Exception {
        verify("Q16", "de", "en", "Am Wochenende ist der Eintritt ins Museum für Kinder kostenlos.", "Museum admission is free for children on weekends.");
    }
    @Test public void exampleR05() throws Exception {
        verify("R05", "ru", "en", "Давай сойдём на следующей остановке и пройдёмся вдоль реки.", "Let's get off at the next stop and walk along the river.");
    }
    @Test public void exampleR08() throws Exception {
        verify("R08", "en", "ru", "The kids won't need lunch money on Friday after all.", "Детям всё-таки не понадобятся деньги на обед в пятницу.");
    }
    @Test public void exampleR12() throws Exception {
        verify("R12", "en", "ru", "Please leave the spare key with whoever's at the front desk.", "Пожалуйста, оставьте запасной ключ тому, кто будет за стойкой регистрации.");
    }
    @Test public void exampleR13() throws Exception {
        verify("R13", "en", "de", "Can we move our appointment up by half an hour?", "Können wir unseren Termin um eine halbe Stunde vorverlegen?");
    }
    @Test public void exampleR15() throws Exception {
        verify("R15", "de", "en", "Seit dem Umzug schlafe ich viel besser als früher.", "I've been sleeping much better since the move.");
    }
    @Test public void exampleR16() throws Exception {
        verify("R16", "de", "en", "Bringst du mir vom Markt ein halbes Kilo Kirschen mit?", "Can you bring me half a kilo of cherries from the market?");
    }
    @Test public void exampleR20() throws Exception {
        verify("R20", "fr", "en", "Le dernier bus du dimanche passe vers neuf heures du soir.", "Sunday's last bus comes by around nine in the evening.");
    }
    @Test public void exampleS01() throws Exception {
        verify("S01", "ru", "en", "Я буду у главного входа минут через пятнадцать.", "I'll be at the main entrance in about 15 minutes.");
    }
    @Test public void exampleS02() throws Exception {
        verify("S02", "ru", "en", "Можно мне кофе с собой и ещё один стаканчик?", "Can I have some coffee to go and an extra cup?");
    }
    @Test public void exampleS03() throws Exception {
        verify("S03", "ru", "en", "В квартире над нами опять потекла труба.", "A pipe started leaking again in the apartment above us.");
    }
    @Test public void exampleS05() throws Exception {
        verify("S05", "ru", "en", "Я записан на среду, но хотел бы перенести приём на пятницу.", "I'm booked for Wednesday, but I'd like to postpone the appointment to Friday.");
    }
    @Test public void exampleS06() throws Exception {
        verify("S06", "ru", "en", "Этот автобус идёт до вокзала или нужно пересаживаться?", "Does this bus go to the train station or do we need to transfer?");
    }
    @Test public void exampleS10() throws Exception {
        verify("S10", "en", "ru", "Please leave the package with the neighbors across the hall.", "Пожалуйста, оставьте посылку соседям напротив.");
    }
    @Test public void exampleS12() throws Exception {
        verify("S12", "en", "ru", "We had to turn back because the trail was closed.", "Нам пришлось вернуться, потому что тропа была закрыта.");
    }
    @Test public void exampleS13() throws Exception {
        verify("S13", "en", "de", "Will these shoes stretch a little over time?", "Werden sich diese Schuhe im Laufe der Zeit ein wenig weiten?");
    }
    @Test public void exampleS15() throws Exception {
        verify("S15", "de", "en", "Ich hab den letzten Zug verpasst und komme erst morgen früh.", "I missed the last train, and I won't arrive until tomorrow morning.");
    }
    @Test public void exampleS19() throws Exception {
        verify("S19", "fr", "en", "On se retrouve devant le cinéma après le boulot ?", "Shall we meet in front of the movie theater after work?");
    }
    @Test public void exampleS20() throws Exception {
        verify("S20", "fr", "en", "J’ai beau essayer, je n’arrive pas à ouvrir la pièce jointe.", "No matter how hard I try, I can't open the attachment.");
    }
}
