package ru.fraza.translate;

import android.content.Context;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;
import static ru.fraza.translate.Engine46.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class Routing494Test {
    private Context app;
    private Boolean packaged;

    @Before public void prepare(){
        app=RuntimeEnvironment.getApplication();
        prefs(app).edit().clear().commit();
        // Exercise routing with and without model weights in the test APK. Never run a mock translation.
        packaged=ReflectionHelpers.getStaticField(Neural48.class,"packaged");
        ReflectionHelpers.setStaticField(Neural48.class,"packaged",true);
    }
    @After public void restore(){
        ReflectionHelpers.setStaticField(Neural48.class,"packaged",packaged);
        Offline47.release();
    }
    private Plan auto(String from,String to,String... text)throws Exception{
        Plan p=plan(app,Arrays.asList(text),from,to,AUTO);
        assertFalse(p.remote());
        return p;
    }
    @Test public void kaithiWordIsAnActualDictionaryTranslation()throws Exception{
        String walk="𑂥𑂳𑂪𑂪";
        Plan p=auto("mag","en",walk);
        assertEquals(Offline47.ID,p.engine);
        assertEquals(Collections.singletonList("walk"),Engine46.run(app,p,false,n->{}));
        assertFalse(p.literal);assertFalse(p.description().contains("NLLB"));
        assertEquals(Offline47.ID,auto("en","mag","walk").engine);
        assertEquals(Neural48.ID,plan(app,p.rows,"mag","en",Neural48.ID).engine);
    }
    @Test public void exactShortTermsOnlyAndOneRoutePerRequest()throws Exception{
        assertEquals(Offline47.ID,auto("en","ru","train station").engine);
        for(String s:Arrays.asList("Train station","train station!","train  station","train station ","this is a test","water"))
            assertEquals(s,Neural48.ID,auto("en","ru",s).engine);
        assertEquals(Neural48.ID,auto("ru","en","мир").engine);
        assertEquals(Neural48.ID,auto("en","ru","train station","I missed my train.").engine);
    }
    @Test public void opusDoesNotConfuseSecondarySensesAndCase()throws Exception{
        assertEquals(Neural48.ID,auto("ru","la","Что ж?").engine);
        assertEquals(Neural48.ID,auto("ru","la","Надо же!").engine);
        assertEquals(Neural48.ID,auto("en","la","turkey").engine);
        assertEquals(Neural48.ID,auto("en","la","I know?").engine);
        assertEquals(Offline47.ID,auto("en","la","Turkey").engine);
        assertEquals(Offline47.ID,auto("en","la","Where is the station?").engine);
        assertEquals(Offline47.ID,auto("en","pam","New sentence.").engine);
        assertEquals(Offline47.ID,plan(app,Collections.singletonList("turkey"),"en","la",Offline47.ID).engine);
    }
    @Test public void onlyApplicableTermsAffectTheRoute()throws Exception{
        Glossary g=new Glossary(app,"en","la");
        g.entries.put("Atlas","Atlas One");g.store(app);
        Plan p=auto("en","la","Atlas","water");
        assertEquals(Offline47.ID,p.engine);
        assertEquals(Arrays.asList("Atlas One","aqua"),Engine46.run(app,p,false,n->{}));
        g.entries.put("station","statio");g.store(app);
        assertEquals(Neural48.ID,auto("en","la","Where is the station?").engine);
        assertEquals(TERMS,auto("en","la","Atlas").engine);
    }
    @Test public void doNotChangeNegationsCompoundsOrIdentifiers()throws Exception{
        Glossary g=new Glossary(app,"en","ru");
        g.entries.put("can","могу");
        String unchanged="can't can’t can't-can no-can can‑do can_id _can 𑂥can can𑂥 𐐀-can";
        assertEquals(unchanged,g.mask(unchanged));
        assertEquals("‘ATX460ZX’ 'ATX460ZX' (ATX460ZX)",g.mask("‘can’ 'can' (can)"));
        assertEquals("$ATX460ZX \\ATX460ZX",g.mask("$can \\can"));
        g.entries.put("can't","не могу");
        assertEquals("ATX460ZX ATX461ZX",g.mask("can't can"));
    }
}
