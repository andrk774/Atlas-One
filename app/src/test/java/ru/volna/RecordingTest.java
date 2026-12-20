package ru.volna;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import android.app.job.*;
import android.content.ComponentName;
import android.os.PersistableBundle;
import java.util.function.IntConsumer;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class RecordingTest {
    @Test public void paddingStopsAtNowAndIsIncludedInConflicts(){
        Guide.Show show=new Guide.Show(600000,900000,"Новости");
        Guide.Show slot=Schedule.window(show,0,1);
        assertEquals(480000,slot.start);assertEquals(1200000,slot.stop);
        slot=Schedule.window(show,630000,2);
        assertEquals(630000,slot.start);assertEquals(1500000,slot.stop);
        assertEquals(show.stop,Schedule.window(show,0,0).stop);
    }
    public static class Host extends Home{
        String note;
        void hint(String text){note=text;}
        void choose(String label,String[] options,IntConsumer callback){}
    }
    @Test public void scheduleBoundary(){
        Host h=Robolectric.buildActivity(Host.class).get();
        JobScheduler jobs=h.getSystemService(JobScheduler.class);
        PersistableBundle args=new PersistableBundle();
        args.putBoolean("rec",true);args.putLong("start",100);args.putLong("end",200);
        args.putString("name","fixture");
        int id=921;
        try{
            assertEquals(JobScheduler.RESULT_SUCCESS,jobs.schedule(new JobInfo.Builder(id,new ComponentName(h,Schedule.class))
                .setExtras(args).setMinimumLatency(10000).build()));
            assertTrue(Extras.conflict(h,new Guide.Show(199,300,"overlap")));
            assertFalse(Extras.conflict(h,new Guide.Show(200,300,"next")));
            assertFalse(Extras.conflict(h,new Guide.Show(10,100,"before")));
            Dvr.active.put("test-channel",new java.io.File("test.mp4"));
            h.prefs().edit().putInt("streams",1).commit();
            assertTrue(Extras.conflict(h,new Guide.Show(200,300,"next")));
        }finally{Dvr.active.remove("test-channel");jobs.cancel(id);}
    }
}
