package ru.atlas.one;

import android.app.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import android.graphics.*;
import java.io.*;
import java.util.*;
import static org.junit.Assert.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LimitsScreenTest {
    SharedPreferences store=Limits.store(RuntimeEnvironment.getApplication());
    ActivityController<LimitsActivity> controller;
    LimitsActivity a;
    @Before public void create(){
        RuntimeEnvironment.setQualifiers("w392dp-h800dp-port-mdpi");
        controller=Robolectric.buildActivity(LimitsActivity.class).setup();a=controller.get();
    }
    @After public void clean(){controller.close();RuntimeEnvironment.setFontScale(1f);}
    View row(String label){return a.getWindow().getDecorView().findViewWithTag(label);}
    AlertDialog dialog(){return ShadowAlertDialog.getLatestAlertDialog();}
    EditText field(){return dialog().getWindow().getDecorView().findViewWithTag("input");}
    void type(String key,String value){
        row(key).performClick();field().setText(value);dialog().getButton(-1).performClick();Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    }
    @Test public void inputAndRotationCommitAsOneBatch(){
        type("parallel","7");type("limitMb","2049");type("down","245");type("up","73");
        type("mb","223000");type("batch","8");type("editorMb","17");
        row("shareMinutes").performClick();field().setText("46");
        assertFalse(store.contains("parallel"));
        controller.recreate();a=controller.get();
        assertEquals("46",field().getText().toString());dialog().getButton(-1).performClick();Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        row("save").performClick();
        assertEquals(73,store.getInt("up",-1));assertEquals(245,store.getInt("down",-1));
        assertEquals(2049,store.getInt("limitMb",-1));assertEquals(7,store.getInt("parallel",-1));
        assertEquals(46*60000L,Limits.sessionMs(store));assertEquals(17,Limits.editorMb(a));
        assertEquals(223000,store.getInt("mb",-1));assertEquals(8,store.getInt("batch",-1));
    }
    @Test public void invalidNumberAndDiscardAreSafe(){
        type("parallel","9");assertTrue(dialog().isShowing());assertNotNull(field().getError());dialog().dismiss();
        type("editorMb","99999999999999999");assertTrue(dialog().isShowing());dialog().dismiss();
        type("shareMinutes","0");assertTrue(dialog().isShowing());dialog().dismiss();
        type("up","70");a.onBackPressed();dialog().getButton(-2).performClick();Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertFalse(store.contains("up"));
    }
    @Test public void unboundedRssNeedsExplicitSave(){
        type("mb","0");row("save").performClick();assertTrue(dialog().isShowing());
        assertFalse(store.contains("mb"));dialog().getButton(-2).performClick();Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        row("save").performClick();dialog().getButton(-1).performClick();Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();assertEquals(0,store.getInt("mb",-1));
        assertFalse(store.getBoolean("rss",false));
    }
    @Test public void resetPreservesAutomationAndDoesNotStartIt(){
        store.edit().putString("feed","https://example.org/one").putInt("parallel",6)
             .putInt("limitMb",10000).putInt("mb",64).putInt("editorMb",2).apply();
        controller.close();controller=Robolectric.buildActivity(LimitsActivity.class).setup();a=controller.get();
        row("reset").performClick();dialog().getButton(-1).performClick();Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
        assertEquals(6,store.getInt("parallel",-1));row("save").performClick();
        assertEquals("https://example.org/one",store.getString("feed",""));
        assertFalse(store.getBoolean("auto",false));assertEquals(2,store.getInt("parallel",-1));
        assertEquals(4,Limits.editorMb(a));assertEquals(512,store.getInt("mb",-1));assertEquals(0,store.getInt("limitMb",-1));
    }
    @Test public void unrelatedSettingChangedInAnotherWindowIsPreserved(){
        type("parallel","5");
        store.edit().putInt("up",140).apply();
        row("save").performClick();assertEquals(5,store.getInt("parallel",-1));
        assertEquals(140,store.getInt("up",-1));
    }
    @Test public void defaultAndPresets()throws Exception{
        View body=a.findViewById(android.R.id.content);
        ru.lab.LabTest.frame(body,"limits");
        row("parallel").performClick();AlertDialog panel=dialog();
        ru.lab.LabTest.frame(panel.getWindow().getDecorView(),"parallel");
        panel.getWindow().getDecorView().findViewWithTag("choose-8").performClick();
        panel.getButton(-1).performClick();row("save").performClick();assertEquals(8,store.getInt("parallel",0));
    }
    @Test public void accessibleNarrowRows()throws Exception{
        RuntimeEnvironment.setQualifiers("w320dp-h568dp-port-mdpi");RuntimeEnvironment.setFontScale(1.3f);controller.recreate();a=controller.get();
        View body=a.findViewById(android.R.id.content);
        body.measure(View.MeasureSpec.makeMeasureSpec(320,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(568,View.MeasureSpec.EXACTLY));body.layout(0,0,320,568);
        for(Limits key:Limits.values()){View v=row(key.key);assertTrue(v.isClickable());assertTrue(v.getHeight()>=48);}
        if(System.getenv("SCREENSHOTS")!=null){
            Bitmap bitmap=Bitmap.createBitmap(320,568,Bitmap.Config.ARGB_8888);body.draw(new Canvas(bitmap));
            try(FileOutputStream stream=new FileOutputStream(new File(System.getenv("SCREENSHOTS"),"small-limits.png"))){
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,stream));
            }finally{bitmap.recycle();}
        }
    }
}
