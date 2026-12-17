package ru.lab;

import org.robolectric.*;
import org.robolectric.annotation.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,36})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class LevelTest {
    @Test public void openLab()throws Exception{
        try(org.robolectric.android.controller.ActivityController<LabActivity> owner=Robolectric.buildActivity(LabActivity.class).setup()){
            LabActivity lab=owner.get();
            assertEquals("home",lab.mode);lab.editExample("example.csproj");
            LocalTools.Profile p=new LocalTools.Profile();p.read(lab.text());
            assertTrue(p.summary().contains("несовместим"));
            lab.onBackPressed();lab.tools("unity");assertEquals("unity",lab.mode);
        }
    }
}
