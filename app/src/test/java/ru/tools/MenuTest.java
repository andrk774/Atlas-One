package ru.tools;
import android.app.Activity;
import android.content.Intent;
import android.speech.RecognizerIntent;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import java.util.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class MenuTest{
    org.robolectric.android.controller.ActivityController<Activity> c;
    Activity a;Hub h;int hit;
    @Before public void start(){
        c=Robolectric.buildActivity(Activity.class).setup();a=c.get();
        h=new Hub(a,"Открыть|Копировать|Текст","Open|Copy|Text",()->hit=1,()->hit=2,()->hit=3);
    }
    @After public void close(){c.close();}
    @Test public void themesAndSize(){
        Set<Integer> backgrounds=new HashSet<>();
        for(int n=0;n<4;n++){h.p.edit().putInt("theme",n).commit();h.update();backgrounds.add(h.background());}
        assertEquals(4,backgrounds.size());
        h.p.edit().putInt("size",0).commit();int old=h.tile("",()->{}).getMinHeight();
        h.p.edit().putInt("size",2).commit();assertTrue(h.tile("",()->{}).getMinHeight()>old);
    }
    @Test public void order(){
        h.p.edit().putString("order","1,1,999,wrong,0").commit();assertEquals(Arrays.asList(1,0,2),h.order());
    }
    @Test public void language(){
        assertEquals("Быстрые действия",h.key().getContentDescription());
        h.p.edit().putBoolean("english",true).commit();h.update();
        assertEquals("Quick actions",h.key().getContentDescription());
    }
    @Test public void spokenSelection(){
        Intent data=new Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS,new ArrayList<>(Arrays.asList("copy")));
        h.result(Hub.SPEAK,Activity.RESULT_CANCELED,data);assertEquals(0,hit);
        h.result(Hub.SPEAK,Activity.RESULT_OK,data);assertEquals(2,hit);
    }
}
