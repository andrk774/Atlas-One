package ru.fraza.translate;

import android.app.*;
import android.content.*;
import android.os.Looper;
import android.view.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;
import static ru.fraza.translate.Engine46.*;
import static ru.fraza.translate.Translator46Test.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w392dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Offline47Test {
    Context app;
    @Before public void prepare(){
        app=RuntimeEnvironment.getApplication();
        prefs(app).edit().clear().putString("engine",Offline47.ID).commit();
        Offline47.release();
    }
    private String lookup(String a,String b,String text)throws Exception{
        Plan p=plan(app,Collections.singletonList(text),a,b,Offline47.ID);
        assertFalse(p.remote());assertEquals(Offline47.ID,p.engine);
        return Engine46.run(app,p,false,i->{}).get(0);
    }
    @Test public void noServicesOrPackagesNeeded()throws Exception{
        assertEquals(233,languages(app).size());
        assertTrue(Cloud46.providers(app).isEmpty());
        assertTrue(Offline47.available(app,"otq","dov"));
        assertTrue(Offline47.available(app,"zh-Hant","en-US"));
        assertFalse(Offline47.available(app,"en","../ru"));
        assertFalse(Offline47.available(app,"ab","ab"));
        assertEquals("вода",lookup("en","ru","water"));
        assertEquals("water",lookup("ru","en","Вода"));
        assertEquals("вода",lookup("de","ru","Wasser"));
        assertEquals("水",lookup("ru","ja","вода"));
        assertEquals("¿Dónde está la farmacia?",lookup("ru","es","Где аптека?"));
    }
    @Test public void realRecordsForRarePairs()throws Exception{
        assertEquals("omwi",lookup("brx","dov","से"));
        assertEquals("से",lookup("dov","brx","omwi"));
        assertEquals("привет",lookup("ja","ru","こんにちは"));
        String glyph=lookup("en","tlh-Piqd","water");
        assertTrue(glyph.codePointAt(0)>=0xf8d0);assertEquals("water",lookup("tlh-Piqd","en",glyph));
        String word=lookup("en","otq","water");
        assertFalse(word.equals("water"));assertEquals("вода",lookup("otq","ru",word));
    }
    @Test public void supportsAliasesAndPreservesInput()throws Exception{
        assertEquals("вода",lookup("en-GB","ru","water"));
        assertEquals("water",lookup("ru","en-US","вода"));
        assertEquals("苹果",lookup("en","zh-Hans","apple"));
        assertEquals("蘋果",lookup("en","zh-Hant","apple"));
        assertEquals("привет",lookup("fr-CA","ru","bonjour"));
        assertEquals("привет",lookup("fr-FR","ru","bonjour"));
    }
    @Test public void longestPhraseHandlesUnknownAndLinks()throws Exception{
        Offline47.Pair p=Offline47.load(app,"en","ru");
        Offline47.Result r=p.translate("I need help, ZzzAtlasName 2026 https://example.org/water");
        assertFalse(r.exact);assertEquals(1,r.unknown);
        assertEquals("мне нужна помощь, ZzzAtlasName 2026 https://example.org/water",r.text);
        assertThrows(Failure.class,()->lookup("en","ru","ZzzAtlasName"));
        assertThrows(Failure.class,()->lookup("en","ru","1234"));
        assertEquals("Где аптека?",lookup("en","ru","Where is the pharmacy?"));
    }
    @Test public void glossaryWinsAndCancellationsPropagate()throws Exception{
        Glossary g=new Glossary(app,"en","ru");
        g.entries.put("Atlas","Атлас");g.entries.put("water","H₂O");g.store(app);
        Plan p=plan(app,Arrays.asList("hello Atlas","water","I need help"),"en","ru",Offline47.ID);
        assertEquals(Arrays.asList("привет Атлас","H₂O","мне нужна помощь"),Engine46.run(app,p,false,i->{}));
        Thread.currentThread().interrupt();
        try{assertThrows(InterruptedException.class,()->Engine46.run(app,p,false,i->{}));}
        finally{Thread.interrupted();}
    }
    @Test public void autoSelectsEmbeddedForUninstalledLanguage()throws Exception{
        Plan p=plan(app,Collections.singletonList("water"),"en","otq",AUTO);
        assertFalse(p.remote());assertEquals(Offline47.ID,p.engine);
        Cloud46.save(app,new CloudApi46.Options("model","http://127.0.0.1:31461/v1","test","en otq"),"",null,false);
        Plan automatic=plan(app,p.rows,"en","otq",AUTO);
        assertFalse(automatic.remote());
        assertTrue(plan(app,Collections.singletonList("ZzzAtlasName"),"en","otq",AUTO).remote());
        Plan local=plan(app,Collections.singletonList("ZzzAtlasName"),"en","otq",LOCAL);
        assertFalse(local.remote());
        assertThrows(Failure.class,()->Engine46.run(app,local,false,i->{}));
    }
    @Test public void defaultScreenAndDictionaryMenu()throws Exception{
        prefs(app).edit().putString("engine",Offline47.ID).apply();
        Intent intent=new Intent(app,TranslatorActivity.class).putExtra("text","Where is the pharmacy?");
        try(ActivityController<TranslatorActivity> ctl=Robolectric.buildActivity(TranslatorActivity.class,intent).setup()){
            Activity a=ctl.get();View root=a.findViewById(android.R.id.content);
            find(root,"Перевести").performClick();
            for(int i=0;i<250&&find(root,"Где аптека?")==null;i++){
                Shadows.shadowOf(Looper.getMainLooper()).idle();Thread.sleep(20);
            }
            assertNotNull(find(root,"Где аптека?"));
            shot(root,"builtin");
            find(root,"Языки офлайн").performClick();
            AlertDialog menu=ShadowAlertDialog.getLatestAlertDialog();
            assertEquals(Neural48.hasMad(app)?9:8,menu.getListView().getCount());
            assertTrue(menu.getListView().getItemAtPosition(7).toString().contains("письменности"));
            Shadows.shadowOf(menu).clickOnItem(2);
            AlertDialog list=ShadowAlertDialog.getLatestAlertDialog();
            assertEquals(233,list.getListView().getCount());list.cancel();
            find(root,"Ещё").performClick();shot(root,"offline-tools");
        }
    }
}
