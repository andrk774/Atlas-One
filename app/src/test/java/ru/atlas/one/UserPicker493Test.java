package ru.atlas.one;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.EditText;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w392dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UserPicker493Test {
    private static AlertDialog dialog(){
        OneTest.waitUi();
        AlertDialog d=(AlertDialog)ShadowDialog.getLatestDialog();
        assertTrue(d.isShowing());
        return d;
    }
    private static View root(Dashboard a){return a.findViewById(android.R.id.content);}
    private static View form(AlertDialog d){return d.getWindow().getDecorView();}
    private static void click(View root,String tag){
        View v=root.findViewWithTag(tag);assertNotNull(tag,v);
        assertTrue(tag,v.performClick());OneTest.waitUi();
    }
    private static void save(AlertDialog dialog,String name){
        ((EditText)form(dialog).findViewWithTag("user-name")).setText(name);
        dialog.getButton(-1).performClick();OneTest.waitUi();
    }
    @Test public void createFromHomeClearsOldTasksAndRejectsInvalidNames(){
        try(ActivityController<Dashboard> c=Robolectric.buildActivity(Dashboard.class).setup()){
            Dashboard home=c.get();
            click(root(home),"local-users");
            click(form(dialog()),"user-add");
            AlertDialog edit=dialog();
            save(edit,"   ");assertTrue(edit.isShowing());
            save(edit,"Владелец");assertTrue(edit.isShowing());
            assertEquals(1,LocalUsers.ids(home).size());
            save(edit,"Алина");
            assertEquals("Алина",LocalUsers.name(home,LocalUsers.active(home)));
            Intent next=Shadows.shadowOf(home).getNextStartedActivity();
            assertEquals(Dashboard.class.getName(),next.getComponent().getClassName());
            int flags=Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK;
            assertEquals(flags,flags&next.getFlags());
            assertTrue(home.isFinishing());
        }
    }
    @Test public void renameAndConfirmedRemovalRespectOwnerAndCurrent(){
        try(ActivityController<Dashboard> c=Robolectric.buildActivity(Dashboard.class).setup()){
            Dashboard home=c.get();String guest=LocalUsers.add(home,"Борис");
            int[] changes={0};
            Runnable changed=()->changes[0]++;
            UserPicker.show(home,changed);
            click(form(dialog()),"user-edit:owner");
            AlertDialog owner=dialog();assertNull(form(owner).findViewWithTag("user-remove"));
            save(owner,"Анна");assertEquals(1,changes[0]);
            UserPicker.show(home,changed);
            click(form(dialog()),"user-select:"+guest);
            assertEquals(guest,LocalUsers.active(home));assertEquals(2,changes[0]);
            UserPicker.show(home,changed);
            AlertDialog list=dialog();click(form(list),"user-edit:"+guest);
            assertNull(form(dialog()).findViewWithTag("user-remove"));dialog().dismiss();
            click(form(list),"user-select:owner");
            assertEquals(3,changes[0]);
            UserPicker.show(home,changed);
            list=dialog();click(form(list),"user-edit:"+guest);
            save(dialog(),"Боря");assertEquals("Боря",LocalUsers.name(home,guest));
            click(form(list),"user-edit:"+guest);AlertDialog edit=dialog();
            click(form(edit),"user-remove");dialog().getButton(-2).performClick();OneTest.waitUi();
            assertTrue(LocalUsers.ids(home).contains(guest));
            click(form(edit),"user-remove");dialog().getButton(-1).performClick();OneTest.waitUi();
            assertFalse(LocalUsers.ids(home).contains(guest));assertEquals(3,changes[0]);
            list.dismiss();
        }
    }
    @Test public void savedSearchAndHistoryStayWithOriginalUser(){
        try(ActivityController<Dashboard> c=Robolectric.buildActivity(Dashboard.class).setup()){
            Dashboard home=c.get();
            SharedPreferences owner=LocalUsers.prefs(home,OnePalette.PREFS);
            click(root(home),"MEDIA");
            assertEquals("MEDIA",owner.getString("recent",""));
            ((EditText)OneTest.find(root(home),null)).setText("радио");
            c.recreate();home=c.get();
            assertEquals("радио",((EditText)OneTest.find(root(home),null)).getText().toString());
            assertTrue(LocalUsers.select(home,LocalUsers.add(home,"Саша")));
            c.recreate();home=c.get();
            assertEquals("",((EditText)OneTest.find(root(home),null)).getText().toString());
            assertFalse(LocalUsers.prefs(home,OnePalette.PREFS).contains("recent"));
            click(root(home),"FILES");
            assertEquals("FILES",LocalUsers.prefs(home,OnePalette.PREFS).getString("recent",""));
            assertEquals("MEDIA",owner.getString("recent",""));
        }
    }
    @Test public void backgroundSwitchReloadsUserAndEightUsersHideAdd(){
        try(ActivityController<Dashboard> c=Robolectric.buildActivity(Dashboard.class).setup()){
            Dashboard home=c.get();
            ((EditText)OneTest.find(root(home),null)).setText("радио");
            c.pause();
            String guest="";
            for(int i=1;i<LocalUsers.LIMIT;i++)guest=LocalUsers.add(home,"Пользователь "+i);
            assertTrue(LocalUsers.select(home,guest));
            c.resume();OneTest.waitUi();
            View page=root(c.get());
            assertEquals("",((EditText)OneTest.find(page,null)).getText().toString());
            click(page,"local-users");
            AlertDialog list=dialog();
            assertNull(form(list).findViewWithTag("user-add"));
            assertTrue(form(list).findViewWithTag("user-select:"+guest).isSelected());
            list.dismiss();
        }
    }
    private void picture(View dialog,int w,int h,String id)throws Exception{
        dialog.measure(View.MeasureSpec.makeMeasureSpec(w-36,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h-60,View.MeasureSpec.AT_MOST));
        int height=dialog.getMeasuredHeight();
        OneTest.layout(dialog,w-36,height);OneTest.picture(dialog,w-36,height,id);
    }
    private void capture(int w,int h,String suffix)throws Exception{
        try(ActivityController<Dashboard> c=Robolectric.buildActivity(Dashboard.class).setup()){
            Dashboard home=c.get();
            String other=LocalUsers.add(home,"Михаил");LocalUsers.add(home,"Светлана");
            View page=root(home);
            OneTest.waitUi();OneTest.layout(page,w,h);OneTest.picture(page,w,h,"users-home-"+suffix);
            assertTrue(page.findViewWithTag("local-users").getWidth()>=48);
            click(page,"local-users");AlertDialog list=dialog();View people=form(list);
            picture(people,w,h,"users-list-"+suffix);
            assertTrue(people.findViewWithTag("user-select:owner").getWidth()>=48);
            assertTrue(people.findViewWithTag("user-edit:owner").getWidth()>=48);
            click(people,"user-edit:"+other);AlertDialog edit=dialog();
            picture(form(edit),w,h,"users-edit-"+suffix);
            edit.dismiss();list.dismiss();
        }
    }
    @Test public void phone()throws Exception{capture(392,820,"phone");}
    @Test @Config(qualifiers="w320dp-h620dp-port-mdpi")
    public void narrow()throws Exception{RuntimeEnvironment.setFontScale(1.5f);capture(320,620,"narrow");}
}
