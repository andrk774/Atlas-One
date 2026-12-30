package ru.fraza.translate;

import android.content.Context;
import java.io.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import static ru.fraza.translate.Engine46.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class Neural48Test {
    private Context app;
    @Before public void before(){
        app=RuntimeEnvironment.getApplication();
        prefs(app).edit().clear().commit();
    }
    @Test public void exactTagsAndUnservedCodes()throws Exception{
        Map<String,Neural48.Language> rows=Neural48.languages(app);
        assertEquals(Offline47.languages(app).keySet(),rows.keySet());
        Tokenizer48 n;Opus48 m;
        try(InputStream in=app.getAssets().open("neural48/tokenizer48.bin")){n=new Tokenizer48(in);}
        try(InputStream in=app.getAssets().open("neural48/en-mul.opus48")){m=new Opus48(in);}
        Opus48 bible;MadTokenizer49 mad;
        try(InputStream in=app.getAssets().open("neural48/bible.opus48")){bible=new Opus48(in);}
        try(InputStream in=app.getAssets().open("neural48/mad49.tok")){mad=new MadTokenizer49(in);}
        int count=0,extra=0,added=0,lab=0;
        for(Neural48.Language language:rows.values()){
            if(!language.supported())continue;
            if(language.klingon()){
                assertEquals("tlh.atlas48",Neural48.filename(language.index(false)));
                assertEquals(256001,n.id(language.nativeTag()));
            }else if(language.meitei()){
                assertEquals("mni_Beng",language.nativeTag());
                assertEquals(0,language.index(true));
            }else if(language.isMad()){
                assertTrue(language.code,mad.id(language.prefix(false))>0);
                assertEquals("en",language.prefix(true));lab++;
            }else if(language.isOpus()){
                int i=language.index(false);
                if(i==1){assertTrue(language.code,m.id(language.prefix(false))>=2);extra++;}
                else if(i==9){
                    assertTrue(language.code,bible.id(language.prefix(false))>=802);
                    assertEquals(2130,bible.id(language.prefix(true)));added++;
                }else{
                    assertNull(language.prefix(true));assertNull(language.prefix(false));
                    assertEquals("en-"+language.key()+".atlas48",Neural48.filename(i));
                    assertEquals(language.key()+"-en.atlas48",Neural48.filename(language.index(true)));added++;
                }
            }else{
                assertTrue(language.code,n.id(language.tag)>=256001);count++;
            }
        }
        assertEquals(177,count);assertEquals(13,extra);assertEquals(10,added);assertEquals(Neural48.hasMad(app)?10:0,lab);
        assertFalse(Neural48.route(rows.get("en-US"),rows.get("en-GB")));
        assertEquals(Neural48.hasKlingon(app),Neural48.route(rows.get("ru"),rows.get("tlh-Latn")));
        assertFalse(Neural48.route(rows.get("ru"),rows.get("mn-Mong")));
        assertTrue(Neural48.route(rows.get("ru"),rows.get("la")));
        assertTrue(Neural48.label("en","gaa").contains("OPUS"));
        assertFalse(Neural48.label("en","crs").contains("через"));
        assertTrue(Neural48.label("bik","ru").contains("через"));
        assertEquals(Neural48.hasKlingon(app),Neural48.route(rows.get("en"),rows.get("tlh-Piqd")));
        assertTrue(Neural48.sameWritingPair(rows.get("mni"),rows.get("mni-Mtei")));
        assertTrue(Neural48.label("mni","mni-Mtei").startsWith("Смена письменности"));
        assertFalse(Neural48.label("mni-Mtei","ru").contains("английский"));
        assertEquals(Neural48.hasMad(app),Neural48.route(rows.get("en"),rows.get("haw")));
        assertFalse(Neural48.route(rows.get("hmn"),rows.get("mww")));
        assertTrue(Neural48.route(rows.get("zh-Hant"),rows.get("zh-Hans")));
    }
    @Test public void guardHmongNameAndDedicatedWeights(){
        Neural48.Language h=new Neural48.Language(new String[]{"mww","~hmn","experimental",""});
        assertEquals("I'm learning to speak Hmong.",h.checkPivot("Kuv tab tom kawm hais lus Hmoob.","I'm learning to speak Khmer."));
        assertEquals("Khmer and Hmong",h.checkPivot("lus Khab Meem thiab lus Hmoob","Khmer and Hmong"));
        assertEquals("Khmer",h.checkPivot("Khmer, lus Hmoob","Khmer"));
        assertEquals("Khmer",h.checkPivot("https://host/lus Hmoob","Khmer"));
        Neural48.Language a=new Neural48.Language(new String[]{"tlh-Latn","!tlh_Latn","experimental",""});
        Neural48.Language b=new Neural48.Language(new String[]{"tlh-Piqd","!tlh_Piqd","experimental",""});
        assertEquals("tlh.atlas48",Neural48.filename(a.index(false)));
        assertEquals("tlh.atlas48",Neural48.filename(b.index(true)));
        assertEquals("nmt.atlas48",Neural48.filename(0));
        assertTrue(Neural48.sameWritingPair(a,b));
        assertEquals("paq vIneH.",b.input(b.output("paq vIneH.")));
    }
    @Test public void rejectCopiesAndRepetitions(){
        assertTrue(Inference48.unreliable("The children are reading a book.","1. The children are reading a book."));
        assertTrue(Inference48.unreliable("A word"," «A WORD» "));
        assertTrue(Inference48.unreliable("Who?","<0xC6><0x94>аа"));
        assertTrue(Inference48.unreliable("We need water.","water water water"));
        assertTrue(Inference48.unreliable("Water.",".."));
        assertTrue(Inference48.wrongScript("<2doi> ","Les enfants lisent un livre."));
        assertFalse(Inference48.wrongScript("<2iu> ","ᐃᒪᖅ."));
        assertFalse(Inference48.unreliable("Thank you.","Mersi."));
        assertFalse(Inference48.unreliable("Water.","ފެން."));
    }
    @Test public void explicitNeuralNeverRoutesToProviderOrDictionary()throws Exception{
        Cloud46.save(app,new CloudApi46.Options("model","http://127.0.0.1:31461/v1","test","ru en otq"),"",null,false);
        List<String> request=Collections.singletonList("This is a sentence.");
        assertThrows(Failure.class,()->plan(app,request,"en","ikt",Neural48.ID));
        assertThrows(Failure.class,()->plan(app,request,"en-US","en",Neural48.ID));
        assertEquals(Offline47.ID,plan(app,request,"en","ru",Offline47.ID).engine);
        if(Neural48.present(app)){
            assertEquals(Offline47.ID,plan(app,request,"en","pam",AUTO).engine);
            assertEquals(Neural48.ID,plan(app,request,"en","pam",Neural48.ID).engine);
            Plan p=plan(app,request,"en","ru",AUTO);
            assertEquals(Neural48.ID,p.engine);assertFalse(p.remote());assertTrue(p.destination.isEmpty());
            assertTrue(plan(app,request,"la","ru",Neural48.ID).description().contains("английский"));
        }else{
            assertThrows(Failure.class,()->plan(app,request,"en","ru",Neural48.ID));
        }
        Glossary g=new Glossary(app,"en","ru");
        g.entries.put(request.get(0),"Тест");g.store(app);
        assertEquals(TERMS,plan(app,request,"en","ru",Neural48.ID).engine);
    }
}
