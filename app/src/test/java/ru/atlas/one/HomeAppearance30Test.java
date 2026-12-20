package ru.atlas.one;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.view.View;
import android.view.WindowManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import androidx.core.graphics.ColorUtils;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import org.junit.Before;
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
@Config(sdk=35,qualifiers="w392dp-h850dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class HomeAppearance30Test {
    private SharedPreferences prefs;
    private HomeTiles tiles;

    @Before public void setup(){
        prefs=RuntimeEnvironment.getApplication().getSharedPreferences(OnePalette.PREFS,0);
        prefs.edit().clear().putInt("motion",1).apply();
        tiles=new HomeTiles(prefs);
    }
    private AlertDialog shown(){
        OneTest.waitUi();
        AlertDialog d=(AlertDialog)ShadowDialog.getLatestDialog();
        assertTrue(d.isShowing());
        return d;
    }
    private void choose(int index){
        ListView list=shown().getListView();
        list.performItemClick(list.getAdapter().getView(index,null,list),index,index);
        OneTest.waitUi();
    }
    @Test public void foldersKeepOrderAndHiddenMembers(){
        assertNotNull(tiles.validate("",""));
        assertNotNull(tiles.validate("","Две\nстроки"));
        tiles.assign("","Дома",EnumSet.of(Section.FILES,Section.LIGHT,Section.DEVICES));
        assertNotNull(tiles.validate("","дома"));
        assertNull(tiles.validate("Дома","дома"));
        List<HomeTiles.Item> visible=tiles.items(Arrays.asList(Section.FILES,Section.MEDIA,Section.DEVICES),true);
        assertEquals(2,visible.size());
        assertEquals(Arrays.asList(Section.FILES,Section.DEVICES),visible.get(0).members);
        tiles.move(visible.get(0),visible.get(1));
        assertEquals(Arrays.asList(Section.MEDIA,Section.FILES,Section.LIGHT,Section.DEVICES),tiles.order().subList(0,4));
        assertEquals(Section.values().length,tiles.order().size());
        tiles.assign("Дома","Свет",EnumSet.of(Section.LIGHT));
        assertEquals("",tiles.folder(Section.FILES));
        assertEquals("Свет",tiles.folder(Section.LIGHT));
        tiles.assign("Свет","",EnumSet.noneOf(Section.class));
        assertEquals(Section.values().length,tiles.items(tiles.order(),true).size());
    }
    @Test public void pickerPersistsAndSearchFindsMembers() throws Exception {
        try(ActivityController<Dashboard> c=Robolectric.buildActivity(Dashboard.class).setup()){
            View root=c.get().findViewById(android.R.id.content);
            root.findViewWithTag("edit-home").performClick();
            OneTest.find(root,"Новая папка").performClick();
            AlertDialog d=shown();
            View form=d.getWindow().getDecorView();
            EditText title=form.findViewWithTag("folder-name");
            d.getButton(-1).performClick();
            assertTrue(d.isShowing());assertNotNull(title.getError());
            title.setText("Медиацентр");
            ((CheckBox)form.findViewWithTag("member:MEDIA")).setChecked(true);
            ((CheckBox)form.findViewWithTag("member:CAPTURE")).setChecked(true);
            d.getButton(-1).performClick();OneTest.waitUi();
            assertNotNull(root.findViewWithTag("folder:Медиацентр"));
            assertNull(root.findViewWithTag("MEDIA"));
            OneTest.find(root,"Готово").performClick();
            c.recreate();
            root=c.get().findViewById(android.R.id.content);
            OneTest.layout(root,392,850);OneTest.picture(root,392,850,"home-folders");
            root.findViewWithTag("folder:Медиацентр").performClick();
            assertEquals(2,shown().getListView().getCount());choose(0);
            assertEquals(Section.MEDIA.screen.getName(),Shadows.shadowOf(c.get()).getNextStartedActivity().getComponent().getClassName());
            ((EditText)OneTest.find(root,null)).setText("медиацентр");
            assertNotNull(root.findViewWithTag("MEDIA"));assertNotNull(root.findViewWithTag("CAPTURE"));
        }
    }
    @Test public void editByTapAndCustomColor() throws Exception {
        assertNull(HomeTiles.parseColor("#123"));
        assertNull(HomeTiles.parseColor("#00FFFFFF"));
        try(ActivityController<Dashboard> c=Robolectric.buildActivity(Dashboard.class).setup()){
            View root=c.get().findViewById(android.R.id.content);
            root.findViewWithTag("edit-home").performClick();
            root.findViewWithTag("FILES").performClick();choose(0);choose(2);
            assertEquals(Section.FILES,tiles.order().get(2));
            root.findViewWithTag("FILES").performClick();choose(2);choose(0);
            AlertDialog d=shown();
            EditText input=d.getWindow().getDecorView().findViewWithTag("tile-color");
            input.setText("#notrgb");d.getButton(-1).performClick();
            assertTrue(d.isShowing());assertNotNull(input.getError());
            input.setText("#fea371");
            TextView preview=(TextView)OneTest.find(d.getWindow().getDecorView(),Section.FILES.label);
            assertNotNull(preview);assertEquals(Color.BLACK,preview.getCurrentTextColor());
            d.getButton(-1).performClick();
            assertEquals(0xfffea371,tiles.color(Section.FILES));
            OneTest.layout(root,392,850);OneTest.picture(root,392,850,"home-edit");
            OneTest.find(root,"Готово").performClick();
            root.findViewWithTag("FILES").performClick();
            assertNotNull(Shadows.shadowOf(c.get()).getNextStartedActivity());
        }
    }
    @Test public void messageInheritsSecureWindowAndRespectsMotionSetting(){
        try(ActivityController<Dashboard> c=Robolectric.buildActivity(Dashboard.class).setup()){
            Dashboard a=c.get();
            a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            AlertDialog d=new ru.tools.FieldDialog(ru.tools.Fields.light(a))
                .setMessage("Проверка").setNegativeButton("Назад",null).show();
            OneTest.waitUi();
            assertTrue((d.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
            assertEquals(0,d.getWindow().getAttributes().windowAnimations);
            assertNotNull(d.findViewById(R.id.field_title));
            d.findViewById(R.id.field_close).performClick();
            assertFalse(d.isShowing());
        }
    }
    @Test public void customColorsAndThemesStayReadable(){
        for(int rgb:new int[]{0xff000000,0xffeeeeee,0xff008077,0xff7b7b7b,0xff4165ef,0xffffffff}){
            assertTrue(ColorUtils.calculateContrast(OnePalette.foreground(rgb),rgb)>=4.5);
            assertTrue(ColorUtils.calculateContrast(OnePalette.icon(rgb,rgb),rgb)>=3);
        }
        for(String theme:new String[]{"Светлая","Тёмная","AMOLED"})for(int i=0;i<4;i++){
            prefs.edit().putString("theme",theme).putInt("accent",i).apply();
            OnePalette p=new OnePalette(RuntimeEnvironment.getApplication());
            assertEquals("AMOLED".equals(theme),p.window==Color.BLACK);
            for(int background:new int[]{p.window,p.card})
                for(int ink:new int[]{p.accent,p.ink,p.muted})
                    assertTrue(theme,ColorUtils.calculateContrast(ink,background)>=4.5);
        }
    }
}
