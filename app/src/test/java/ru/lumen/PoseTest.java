package ru.lumen;

import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class PoseTest {
    @Test public void exactFrameAndPoseRoundTrip(){
        try(org.robolectric.android.controller.ActivityController<Main> controller=Robolectric.buildActivity(Main.class).setup()){
            Main activity=controller.get();
            activity.setFrame(61);float f=activity.scope.f;
            activity.setFrame(62);activity.setFrame(61);
            assertEquals(f,activity.scope.f,0);
            activity.setFrame(-1);assertEquals(0,activity.frame);
            activity.setFrame(200);assertEquals(Main.FRAMES,activity.frame);
            activity.pose[0]=14;activity.pose[1]=66;activity.savePose();
            java.util.Arrays.fill(activity.pose,0);
            assertTrue(activity.loadPose());
            assertArrayEquals(new int[]{14,66,0,0},activity.pose);
        }
    }
    @Test public void staleSavedModelFallsBackAndClampsJoints(){
        android.os.Bundle state=new android.os.Bundle();
        state.putInt("model",98);state.putIntArray("joints",new int[]{-1,300,500,6});
        try(org.robolectric.android.controller.ActivityController<Main> c=Robolectric.buildActivity(Main.class).create(state).start().resume()){
            Main a=c.get();
            assertEquals(0,a.mode);assertEquals(0,a.pose[0]);assertEquals(Main.LIMITS[1],a.pose[1]);
            assertTrue(a.scope.getContentDescription().toString().contains("Скелет"));
        }
    }
}
