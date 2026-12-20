package ru.atlas.one;

import android.app.*;
import android.content.Intent;
import android.view.*;
import android.widget.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;
import ru.tools.Fields;
import ru.tools.FieldDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ChoiceTest {
    @Before public void setup(){RuntimeEnvironment.setQualifiers("w392dp-h850dp-port-mdpi");}
    @After public void done(){RuntimeEnvironment.setFontScale(1);}
    static AlertDialog shown(){OneTest.waitUi();return (AlertDialog)ShadowDialog.getLatestDialog();}
    static View draw(AlertDialog dialog,int width,int max,String file)throws Exception{
        assertNotNull(dialog);assertTrue(dialog.isShowing());
        View v=dialog.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(max,View.MeasureSpec.AT_MOST));
        v.layout(0,0,width,v.getMeasuredHeight());
        OneTest.picture(v,width,v.getHeight(),file);
        View close=v.findViewById(R.id.field_close);assertNotNull(close);
        assertTrue(close.getHeight()>=48&&close.getWidth()>=48);
        assertEquals(Fields.BLUE,((TextView)close).getCurrentTextColor());
        assertTrue(dialog.getListView().getHeight()>0);
        return v;
    }
    static void choose(AlertDialog d,int i){
        ListView l=d.getListView();
        l.performItemClick(l.getAdapter().getView(i,null,l),i,i);OneTest.waitUi();
    }
    @Test public void sheetAndSelection()throws Exception{
        try(org.robolectric.android.controller.ActivityController<Peer> c=Robolectric.buildActivity(Peer.class).setup()){
            Peer a=c.get();
            View root=a.findViewById(android.R.id.content);
            OneTest.layout(root,392,840);
            Spinner s=root.findViewWithTag("cast-quality");
            assertNotNull(s);assertEquals(1,s.getSelectedItemPosition());
            s.performClick();AlertDialog d=shown();
            View view=draw(d,354,700,"choice-quality");
            assertNotNull(OneTest.find(view,"Качество трансляции"));
            assertEquals(1,d.getListView().getCheckedItemPosition());
            d.findViewById(R.id.field_close).performClick();assertFalse(d.isShowing());
            assertEquals(1,s.getSelectedItemPosition());
            s.performClick();d=shown();choose(d,2);
            assertFalse(d.isShowing());assertEquals(2,s.getSelectedItemPosition());
            s.performClick();d=shown();d.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN,android.view.KeyEvent.KEYCODE_BACK));d.dispatchKeyEvent(new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP,android.view.KeyEvent.KEYCODE_BACK));
            assertFalse(d.isShowing());assertEquals(2,s.getSelectedItemPosition());
        }
    }
    @Test public void dashboard()throws Exception{
        try(org.robolectric.android.controller.ActivityController<Dashboard> c=Robolectric.buildActivity(Dashboard.class,
                new Intent(RuntimeEnvironment.getApplication(),Dashboard.class).putExtra("customize",true)).setup()){
            AlertDialog d=shown();View v=draw(d,354,786,"choice-home");
            assertNotNull(OneTest.find(v,"Главный экран"));assertNotNull(OneTest.find(v,"Тема"));
            assertNotNull(OneTest.find(v,"Плитки"));assertEquals(10,d.getListView().getCount());
            assertNotNull(OneTest.find(v,"Видимость"));assertNotNull(OneTest.find(v,"Цвет"));
            choose(d,0);AlertDialog t=shown();View tv=draw(t,354,786,"choice-theme");
            assertNotNull(OneTest.find(tv,"AMOLED"));
            assertEquals(1,t.getListView().getCheckedItemPosition());t.cancel();
        }
    }
    @Test public void smallAndLong()throws Exception{
        RuntimeEnvironment.setQualifiers("w320dp-h480dp-port-mdpi");RuntimeEnvironment.setFontScale(1.4f);
        try(org.robolectric.android.controller.ActivityController<Activity> c=Robolectric.buildActivity(Activity.class).setup()){
            String[] items=new String[120];for(int n=0;n<items.length;n++)items[n]="Вариант "+n+" с длинным названием для выбора";
            int[] calls={0};
            AlertDialog d=new FieldDialog(c.get()).setTitle("Выбор устройства").setItems(items,(x,i)->calls[0]=i).show();
            OneTest.waitUi();draw(d,288,405,"choice-small");
            assertTrue(d.getListView().getChildCount()<120);
            assertEquals(0,d.getListView().getDividerHeight());
            choose(d,116);assertEquals(116,calls[0]);assertFalse(d.isShowing());
        }
    }
    @Test public void multi()throws Exception{
        try(org.robolectric.android.controller.ActivityController<Activity> c=Robolectric.buildActivity(Activity.class).setup()){
            boolean[] flags={true,false};
            AlertDialog d=new FieldDialog(c.get()).setTitle("Файлы").setMultiChoiceItems(new String[]{"Документы","Музыка"},flags,(x,i,on)->flags[i]=on).setPositiveButton("Готово",null).show();
            OneTest.waitUi();draw(d,354,660,"choice-multiple");
            choose(d,1);assertTrue(d.isShowing());assertTrue(flags[0]&&flags[1]);
            d.cancel();
        }
    }
}
