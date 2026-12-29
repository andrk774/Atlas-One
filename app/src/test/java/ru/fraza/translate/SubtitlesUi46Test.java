package ru.fraza.translate;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class SubtitlesUi46Test {
    static View find(View v,String label){
        if(label.isEmpty()&&v instanceof ListView)return v;
        if(v instanceof TextView&&((TextView)v).getText().toString().equals(label))return v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
            View result=find(((ViewGroup)v).getChildAt(i),label);if(result!=null)return result;
        }
        return null;
    }
    @Test public void rejectOutputAliasingSource(){
        Uri a=Uri.parse("content://drive/document/123");
        assertTrue(Subtitles46.same(a,Uri.parse("content://drive/tree/docs/document/123")));
        assertTrue(Subtitles46.same(a,Uri.parse("content://drive/document/123?v=3")));
        assertFalse(Subtitles46.same(a,Uri.parse("content://drive/document/345")));
    }
    @Test public void pickedFileAndExplicitApply()throws Exception{
        try(ActivityController<Subtitles46> ctl=Robolectric.buildActivity(Subtitles46.class).setup()){
            Subtitles46 a=ctl.get();View root=a.findViewById(android.R.id.content);Uri u=Uri.parse("content://fixture/source.srt");
            Shadows.shadowOf(a.getContentResolver()).registerInputStreamSupplier(u,()->new ByteArrayInputStream(Srt46Test.RAW.getBytes(StandardCharsets.UTF_8)));
            ListView list=(ListView)find(root,"");assertNotNull(list);
            assertFalse(find(root,"Экспорт").isEnabled());
            a.onActivityResult(4610,Activity.RESULT_OK,new Intent().setData(u));
            for(int j=0;j<200&&list.getCount()<2;j++){Thread.sleep(12);Shadows.shadowOf(Looper.getMainLooper()).idle();}
            assertEquals(2,list.getCount());
            View row=list.getAdapter().getView(0,null,list);
            list.performItemClick(row,0,0);
            find(root,"Перевести").performClick();
            Intent target=Shadows.shadowOf(a).getNextStartedActivity();
            assertNotNull(target);assertEquals(TranslatorActivity.class.getName(),target.getComponent().getClassName());
            a.onActivityResult(4611,Activity.RESULT_OK,new Intent().putStringArrayListExtra("translations",new ArrayList<>(Arrays.asList("Привет","мир"))));
            assertTrue(find(root,"Экспорт").isEnabled());
            String first=((TextView)list.getAdapter().getView(0,row,list)).getText().toString();
            assertTrue(first.contains("<i>Привет</i>"));assertTrue(first.contains("Hello"));assertFalse(first.contains("Bye"));
        }
    }
}
