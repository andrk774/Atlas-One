package ru.tools;

import android.app.Activity;
import android.view.View;
import android.view.WindowManager;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
public class Core491Test {
    @Test public void unlockInAnotherWindowRestoresOnlyGuardHiddenContent(){
        try(ActivityController<Activity> ctl=Robolectric.buildActivity(Activity.class).setup()){
            Activity a=ctl.get();
            Guard g=(Guard)a.getApplication();
            View content=a.findViewById(android.R.id.content);
            Hub.prefs(a).edit().putBoolean("lock",true).commit();
            g.onActivityStopped(a);
            assertEquals(View.INVISIBLE,content.getVisibility());
            Hub.prefs(a).edit().putBoolean("lock",false).commit();
            g.onActivityStarted(a);
            assertEquals(View.VISIBLE,content.getVisibility());
            content.setVisibility(View.GONE);
            g.onActivityStarted(a);
            assertEquals(View.GONE,content.getVisibility());
        }
    }

    @Test public void backupPasswordDoesNotAppearInSystemCaptures(){
        try(ActivityController<ru.atlas.one.SettingsTransfer> ctl=
                Robolectric.buildActivity(ru.atlas.one.SettingsTransfer.class).setup()){
            assertTrue((ctl.get().getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
        }
    }

    @Test public void groupsKeepOriginalSelectionDuringSearch(){
        ChoiceList choices=new ChoiceList(new String[]{"a","b","c","d"}).heading(0,"Дом").heading(2,"Путь");
        FieldDialog.SearchChoices filter=new FieldDialog.SearchChoices(choices);
        filter.filter("пУтЬ");assertEquals(2,filter.getCount());assertEquals(3,filter.getItemId(1));
        filter.filter(" дом ");assertEquals("b",filter.getItem(1));
    }
}
