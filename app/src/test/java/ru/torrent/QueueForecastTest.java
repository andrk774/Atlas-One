package ru.torrent;

import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class QueueForecastTest {
    private Transfer.Live task(int number,boolean running,boolean background){
        String id=String.format(Locale.ROOT,"%040d",number);
        Jobs.Item item=new Jobs.Item(new Engine.Meta(id,"Job "+number,1,number*1048576L,null));
        Transfer.Live live=new Transfer.Live(item);
        live.running=running;live.scheduled=background;
        return live;
    }
    @Test public void decliningPreviewDoesNotChangeLimitsAndApprovalMatchesPlan(){
        android.content.Context app=RuntimeEnvironment.getApplication();
        Policy policy=new Policy(app);
        policy.prefs.edit().putInt("battery",0).putInt("parallel",2).apply();
        Transfer.Live older=task(1,true,false),newer=task(2,true,false);
        Transfer.active.put(older.id,older);Transfer.active.put(newer.id,newer);
        try(org.robolectric.android.controller.ActivityController<ru.atlas.one.LimitsActivity> page=
            Robolectric.buildActivity(ru.atlas.one.LimitsActivity.class).setup()){
            android.view.View root=page.get().getWindow().getDecorView();
            root.findViewWithTag("parallel").performClick();
            android.app.AlertDialog edit=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            edit.getWindow().getDecorView().findViewWithTag("choose-1").performClick();
            edit.getButton(-1).performClick();
            root.findViewWithTag("save").performClick();
            android.app.AlertDialog preview=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            assertTrue(preview.isShowing());assertEquals(2,policy.parallel());
            java.util.ArrayList<android.view.View> matches=new java.util.ArrayList<>();
            preview.getWindow().getDecorView().findViewsWithText(matches,"Job 2",android.view.View.FIND_VIEWS_WITH_TEXT);
            assertFalse(matches.isEmpty());
            preview.getButton(-2).performClick();
            assertEquals(2,policy.parallel());assertFalse(newer.hold);
            root.findViewWithTag("save").performClick();
            org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(-1).performClick();
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertEquals(1,policy.parallel());
            Map<String,String> actual=QueueForecast.current(policy,"");
            assertEquals("",actual.get(older.id));
            assertTrue(actual.get(newer.id).contains("Лимит"));
        }finally{
            Transfer.active.remove(older.id,older);Transfer.active.remove(newer.id,newer);
        }
    }
    @Test public void loweredLimitKeepsOldestRunningAndDoesNotPreemptCopy(){
        Transfer.Live a=task(1,true,false),b=task(2,true,true),c=task(3,true,false);
        c.copying=true;
        Map<String,String> forecast=QueueForecast.plan(Arrays.asList(b,c,a),2,0,0,"");
        assertEquals("",forecast.get(a.id));
        assertTrue(forecast.get(b.id).contains("2"));
        assertEquals("",forecast.get(c.id));
        assertFalse(b.hold);
    }
    @Test public void sizeGateDoesNotConsumeSlotAndSeedsHaveTheirOwnLimit(){
        Transfer.Live big=task(4,true,false),waiting=task(1,false,false),seed=task(2,true,false);
        seed.seeding=true;
        Map<String,String> forecast=QueueForecast.plan(Arrays.asList(big,waiting,seed),1,1048576L,0,"");
        assertTrue(forecast.get(big.id).contains("размер"));
        assertEquals("",forecast.get(waiting.id));
        assertEquals("",forecast.get(seed.id));
        assertEquals("Wi-Fi",QueueForecast.plan(Arrays.asList(seed),2,0,0,"Wi-Fi").get(seed.id));
    }
}
