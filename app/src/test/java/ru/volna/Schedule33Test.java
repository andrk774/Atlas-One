package ru.volna;

import android.app.AlertDialog;
import android.app.job.*;
import android.os.Looper;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class Schedule33Test {
    @Test public void freeRepeatNeedsConfirmationAndKeepsTheOtherJob(){
        Home h=Robolectric.buildActivity(RecordingTest.Host.class).get();
        JobScheduler jobs=h.getSystemService(JobScheduler.class);
        long start=System.currentTimeMillis()+3600000L;
        Playlist.Item channel=new Playlist.Item("TV","https://example.org/live","Новости","tv");
        Guide.Show blocked=new Guide.Show(start,start+600000,"Серия 1");
        Guide.Show repeated=new Guide.Show(start+3600000,start+4200000,"серия  1");
        h.guide.schedules.put("tv",Arrays.asList(blocked,
                new Guide.Show(start+610000,start+1210000,"Серия 1"),repeated));
        Schedule.schedule(h,new Playlist.Item("Другая","https://example.org/other","Эфир"),new Guide.Show(start,start+600000,"Другая"),true,0);
        int original=jobs.getAllPendingJobs().get(0).getId();
        Schedule.schedule(h,channel,blocked,true,1);
        AlertDialog dialog=(AlertDialog)ShadowDialog.getLatestDialog();
        assertEquals(1,jobs.getAllPendingJobs().size());
        dialog.getButton(-2).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1,jobs.getAllPendingJobs().size());
        Schedule.schedule(h,channel,blocked,true,1);
        ((AlertDialog)ShadowDialog.getLatestDialog()).getButton(-1).performClick();
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertEquals(2,jobs.getAllPendingJobs().size());
        assertNotNull(jobs.getPendingJob(original));
        for(JobInfo job:jobs.getAllPendingJobs())if(job.getId()!=original){
            assertEquals(start+3480000,job.getExtras().getLong("start"));
            assertEquals(start+4500000,job.getExtras().getLong("end"));
        }
        Schedule.schedule(h,channel,repeated,true,0);
        assertEquals(2,jobs.getAllPendingJobs().size());
        jobs.cancelAll();
    }
}
