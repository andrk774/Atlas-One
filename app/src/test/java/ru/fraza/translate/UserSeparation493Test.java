package ru.fraza.translate;

import android.app.Activity;
import android.content.Context;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import ru.atlas.one.LocalUsers;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class UserSeparation493Test {
    private final Context c=RuntimeEnvironment.getApplication();
    private final String[] files={"atlas.one.launcher","translate46","data.fraza","atlas.translate.providers.v1","atlas.desktop.saves"};

    @Test public void oldDataIsKeptAndEachNewUserHasAnEmptyNamespace(){
        for(String file:files)c.getSharedPreferences(file,0).edit().putString("key","legacy").apply();
        String other=LocalUsers.add(c,"  Лена  ");
        assertEquals("Лена",LocalUsers.name(c,other));
        assertThrows(IllegalArgumentException.class,()->LocalUsers.add(c,"леНА"));
        assertTrue(LocalUsers.select(c,other));
        for(String file:files){
            assertTrue(LocalUsers.prefs(c,file).getAll().isEmpty());
            LocalUsers.prefs(c,file).edit().putString("key","second").apply();
        }
        assertTrue(LocalUsers.rename(c,other,"Алёна"));
        assertEquals("second",Engine46.prefs(c).getString("key",null));
        assertFalse(LocalUsers.remove(c,other));
        assertFalse(LocalUsers.remove(c,LocalUsers.OWNER));
        assertFalse(LocalUsers.select(c,"bad"));
        assertEquals(other,LocalUsers.active(c));
        assertTrue(LocalUsers.select(c,LocalUsers.OWNER));
        for(String file:files)assertEquals("legacy",LocalUsers.prefs(c,file).getString("key",null));
        assertTrue(LocalUsers.remove(c,other));
        for(String file:files)assertTrue(c.getSharedPreferences(file+".user."+other,0).getAll().isEmpty());
        assertFalse(LocalUsers.select(c,other));
        String fresh=LocalUsers.add(c,"Алёна");
        assertNotEquals(other,fresh);
        assertTrue(LocalUsers.select(c,fresh));
        assertTrue(Engine46.prefs(c).getAll().isEmpty());
    }
    @Test public void staleTranslationCannotRunAfterSwitch()throws Exception{
        Engine46.Plan p=Engine46.plan(c,Collections.singletonList("hello"),"en","ru",Offline47.ID);
        LocalUsers.select(c,LocalUsers.add(c,"Маша"));
        assertThrows(Engine46.Failure.class,()->Engine46.run(c,p,true,n->fail()));
    }
    @Test public void screenRetainsOriginalProfileAndCannotWriteToAnother(){
        try(var controller=Robolectric.buildActivity(Activity.class).setup()){
            Activity a=controller.get();
            assertEquals(LocalUsers.OWNER,LocalUsers.bind(a));
            LocalUsers.select(c,LocalUsers.add(c,"Дима"));
            Engine46.prefs(a).edit().putString("test","first").apply();
            assertFalse(Engine46.prefs(c).contains("test"));
            assertEquals("first",c.getSharedPreferences("translate46",0).getString("test",null));
        }
    }
    @Test public void decodingBudgetIsBounded(){
        assertTrue(Inference48.useBeam("auto",true,32));
        assertFalse(Inference48.useBeam("auto",false,10));
        assertTrue(Inference48.useBeam("beam",false,3));
        assertFalse(Inference48.useBeam("beam",true,33));
        assertFalse(Inference48.useBeam("fast",true,32));
        assertFalse(Inference48.useBeam("invalid",true,1));
    }
}
