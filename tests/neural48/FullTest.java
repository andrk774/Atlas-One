package ru.fraza.translate;
import android.content.Context;
import android.app.AlertDialog;
import android.view.View;
import android.content.DialogInterface;
import android.os.Looper;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.android.controller.ActivityController;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import static org.junit.Assert.*;
import static ru.fraza.translate.Engine46.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
// Match EmbeddedScreen48 so Robolectric can reuse the loader of the JNI library.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class FullTest {
    @Test public void opusMenu()throws Exception {
        Context c=RuntimeEnvironment.getApplication();
        prefs(c).edit().clear().putString("from","en").putString("to","ru").commit();
        try(ActivityController<TranslatorActivity> ctl=Robolectric.buildActivity(TranslatorActivity.class).setup()){
            View root=ctl.get().findViewById(android.R.id.content);
            Translator46Test.find(root,"Языки офлайн").performClick();
            AlertDialog menu=ShadowAlertDialog.getLatestAlertDialog();
            Shadows.shadowOf(menu).clickOnItem(6);
            AlertDialog list=ShadowAlertDialog.getLatestAlertDialog();
            assertEquals(23,list.getListView().getCount());
            Shadows.shadowOf(list).clickOnItem(0);
            AlertDialog preview=ShadowAlertDialog.getLatestAlertDialog();
            preview.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(Neural48.ID,prefs(c).getString("engine",""));
            assertEquals("en",prefs(c).getString("from",""));
            assertTrue(Neural48.languages(c).get(prefs(c).getString("to","")).isOpus());
        }
    }
    @Test public void knownPhraseAndManualOverride()throws Exception{
        Context c=RuntimeEnvironment.getApplication();
        List<String> phrase=Collections.singletonList("sister");
        Plan exact=plan(c,phrase,"en","crs",AUTO);
        assertEquals(Offline47.ID,exact.engine);
        assertEquals("ser",Engine46.run(c,exact,false,k->{}).get(0));
        assertFalse(exact.literal);
        assertEquals(Neural48.ID,plan(c,phrase,"en","crs",Neural48.ID).engine);
        Plan clock=plan(c,Collections.singletonList("Поезд отправляется в 18:45."),"ru","en",AUTO);
        assertTrue(Engine46.run(c,clock,false,k->{}).get(0).contains("18:45"));
    }
    @Test public void appPipeline()throws Exception {
        Context c=RuntimeEnvironment.getApplication();
        // present() already validates lengths and offsets for every required model.
        // A second openFd just for logging copies whole assets into the Robolectric heap.
        assertTrue(Neural48.present(c));
        Plan p=plan(c,Arrays.asList("My sister left her blue notebook on the kitchen table yesterday.","The children are reading a book in the garden."),"en","ru",AUTO);
        assertEquals(Neural48.ID,p.engine);
        assertFalse(p.remote());
        ArrayList<String> out=Engine46.run(c,p,false,k->{});
        System.out.println("OUT "+out);
        assertTrue(out.get(0).contains("сестр"));
        assertEquals(2,out.size());
        Plan latin=plan(c,Arrays.asList("Дети читают книгу в саду."),"ru","la",Neural48.ID);
        List<String> viaEnglish=Engine46.run(c,latin,false,k->{});
        assertTrue(viaEnglish.get(0).contains("librum"));
        System.out.println("OPUS "+viaEnglish);
        for(String[] pair:new String[][]{
            {"en","gaa","You can eat that flower.","Obaanyɛ"},
            {"gaa","en","Obaanyɛ oye nakai fɔfɔi lɛ.","flower"},
            {"en","crs","Thank you.","Mersi"},
            {"crs","en","Mersi.","Thank"},
            {"en","bik","Where did you put my red shoes?","sapatos"},
            {"bik","en","Saen nindo ibinugtak an sakong pulang sapatos?","shoes"},
            {"en","pam","We need clean water.","danum"},
            {"pam","en","Kailangan tamu ing malinis a danum.","water"},
        }){
            Plan check=plan(c,Collections.singletonList(pair[2]),pair[0],pair[1],Neural48.ID);
            assertFalse(check.remote());
            String outText=Engine46.run(c,check,false,k->{}).get(0);
            System.out.println(pair[0]+" -> "+pair[1]+" "+outText);
            assertTrue(outText,outText.contains(pair[3]));
        }
        if(Neural48.hasMad(c)){
            String outText=Neural48.translate(c,"en","haw","I like to read books.");
            System.out.println("MADLAD "+outText);
            assertTrue(outText.contains("puke"));
        }
    }
}
