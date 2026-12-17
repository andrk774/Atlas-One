package ru.torrent;

import android.app.*;
import android.content.*;
import android.view.*;
import java.util.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LimitsTest {
    Context app=RuntimeEnvironment.getApplication();
    Policy p=new Policy(app);
    @Test public void eightSlotsAndCorruptPreferences(){
        p.prefs.edit().putInt("parallel",8).apply();
        assertTrue(Rules.slot(7,p.parallel()));assertFalse(Rules.slot(8,p.parallel()));
        p.prefs.edit().putInt("parallel",1000).apply();assertEquals(2,p.parallel());
    }
    @Test public void oneFeedEntryAndNoRssCap()throws Exception{
        p.prefs.edit().putBoolean("auto",true).putInt("battery",0).putBoolean("rss",true)
            .putString("feed",AutomationTest.FEED).putString("term","doc").putInt("mb",0).putInt("batch",1).apply();
        List<Sources.Result> rows=new ArrayList<>();
        for(int i=1;i<=4;i++)rows.add(new Sources.Result("DOC "+i,AutomationTest.FEED+"/"+i));
        Jobs store=new Jobs(app);
        for(int i=1;i<=4;i++){
            assertEquals(1,Automation.importEntries(p,store,AutomationTest.FEED,"doc",rows,new AutomationTest.Reader()));
            assertEquals(i,store.list().size());assertEquals(0,store.get(AutomationTest.id(i)).cap);
        }
    }
    @Test public void configuredTimeShownBeforeSharing(){
        p.prefs.edit().putInt("shareMinutes",27).apply();
        try(org.robolectric.android.controller.ActivityController<Torrents> host=Robolectric.buildActivity(Torrents.class).setup()){
            Nearby.host(host.get().tools);
            AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
            ArrayList<View> views=new ArrayList<>();d.getWindow().getDecorView().findViewsWithText(views,"27",View.FIND_VIEWS_WITH_TEXT);
            assertFalse(views.isEmpty());assertNull(host.get().host);d.dismiss();
        }
    }
    @Test public void oldFeedJobsFollowCurrentPolicy()throws Exception{
        Jobs.Item item=new Jobs.Item(new Engine.Meta(AutomationTest.id(1),"test",1,1,null));
        long unit=1048576L;item.cap=6*unit;
        org.json.JSONObject old=new org.json.JSONObject(item.json());old.remove("fromFeed");
        Jobs.Item restored=new Jobs.Item(old.toString());
        assertTrue(restored.fromFeed);
        p.prefs.edit().putInt("limitMb",90).putInt("mb",99).putInt("down",1000000).putInt("up",377).apply();
        assertEquals(90*unit,p.capFor(restored));assertEquals(1024000000,p.down());assertEquals(377*1024,p.up());
        p.prefs.edit().putInt("mb",10).apply();assertEquals(10*unit,p.capFor(restored));
        p.prefs.edit().putInt("mb",0).apply();assertEquals(90*unit,p.capFor(restored));
        p.prefs.edit().putInt("limitMb",0).apply();assertEquals(0,p.capFor(restored));
        restored.cap=0;assertTrue(new Jobs.Item(restored.json()).fromFeed);
        p.prefs.edit().putInt("limitMb",2097152).apply();assertEquals(2097152L*unit,p.capFor(restored));
    }
    @Test public void openFromQueue(){
        try(org.robolectric.android.controller.ActivityController<Torrents> owner=Robolectric.buildActivity(Torrents.class).setup()){
            ArrayList<View> matches=new ArrayList<>();
            owner.get().getWindow().getDecorView().findViewsWithText(matches,"Лимиты",View.FIND_VIEWS_WITH_TEXT);
            assertFalse(matches.isEmpty());assertTrue(matches.get(0).performClick());
            Intent i=Shadows.shadowOf(owner.get()).getNextStartedActivity();assertNotNull(i);
            assertEquals("ru.atlas.one.LimitsActivity",i.getComponent().getClassName());
        }
    }
}
