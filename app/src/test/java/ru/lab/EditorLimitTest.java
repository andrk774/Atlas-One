package ru.lab;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.io.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class EditorLimitTest {
    @Test public void editorRechecksLimitBeforeOpeningAndPreservesDraft()throws Exception{
        try(org.robolectric.android.controller.ActivityController<LabActivity> owner=Robolectric.buildActivity(LabActivity.class).setup()){
            LabActivity a=owner.get();a.edit("draft.txt","Несохранённый текст");
            android.content.SharedPreferences p=a.getSharedPreferences("bt.controls",0);
            byte[] bytes=new byte[4*1048576+1];
            assertThrows(IOException.class,()->a.read(new ByteArrayInputStream(bytes)));
            p.edit().putInt("editorMb",6).apply();
            assertEquals(bytes.length,a.read(new ByteArrayInputStream(bytes)).length);
            p.edit().putInt("editorMb",1).apply();
            assertThrows(IOException.class,()->a.read(new ByteArrayInputStream(bytes,0,1048577)));
            assertEquals(1048576,a.read(new ByteArrayInputStream(bytes,0,1048576)).length);
            assertEquals("Несохранённый текст",a.text());
        }
    }
}
