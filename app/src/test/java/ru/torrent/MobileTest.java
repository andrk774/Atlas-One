package ru.torrent;
import android.app.*;
import android.app.job.JobScheduler;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,27,28,29,30,31,32,33,34,35,36})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class MobileTest {
    @Test public void dialogsAndScheduledJob()throws Exception{
        RuntimeEnvironment.setQualifiers("w320dp-h560dp-port-mdpi");
        try(org.robolectric.android.controller.ActivityController<Torrents> owner=Robolectric.buildActivity(Torrents.class).setup()){
            Torrents a=owner.get();assertFalse(a.policy.auto());assertNull(a.host);
            for(Runnable open:new Runnable[]{a.tools::settings,a.tools::automation,a.tools::servers,()->a.tools.login(false),()->Nearby.join(a.tools),a.tools::search}){
                open.run();AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
                assertTrue(dialog.isShowing());dialog.dismiss();
            }
            a.policy.prefs.edit().putBoolean("auto",true).apply();Automation.configure(a,a.policy);
            assertNotNull(a.getSystemService(JobScheduler.class).getPendingJob(Automation.ID));
            a.policy.prefs.edit().putBoolean("auto",false).apply();Automation.configure(a,a.policy);
            try(org.robolectric.android.controller.ActivityController<ru.atlas.one.LimitsActivity> settings=Robolectric.buildActivity(ru.atlas.one.LimitsActivity.class).setup()){
                assertEquals(4,ru.atlas.one.Limits.editorMb(settings.get()));
                assertTrue(settings.get().getWindow().getDecorView().findViewWithTag("editorMb").performClick());
                AlertDialog prompt=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
                assertTrue(prompt.isShowing());prompt.dismiss();
            }
            System.out.println("Dialogs and scheduling on API "+android.os.Build.VERSION.SDK_INT);
        }
    }
}
