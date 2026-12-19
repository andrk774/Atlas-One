package ru.atlas.one;

import android.app.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;
import ru.volna.LightActivity;
import ru.tools.Fields;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class FieldSheetsTest {
    @Before public void start(){RuntimeEnvironment.setQualifiers("w392dp-h850dp-port-mdpi");}
    @After public void stop(){RuntimeEnvironment.setFontScale(1f);}
    private static AlertDialog latest(){return (AlertDialog)ShadowDialog.getLatestDialog();}
    private static View render(AlertDialog d,int w,int h,String name)throws Exception{
        OneTest.waitUi();
        View v=d.getWindow().getDecorView();
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),
          View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.AT_MOST));
        v.layout(0,0,w,v.getMeasuredHeight());
        OneTest.picture(v,w,v.getHeight(),name);
        View close=v.findViewById(R.id.field_close);
        assertTrue(close.getWidth()>=48&&close.getHeight()>=48);
        assertEquals(Fields.BLUE,((TextView)close).getCurrentTextColor());
        return v;
    }
    @Test public void aboutFromDashboard()throws Exception{
        try(org.robolectric.android.controller.ActivityController<Dashboard> o=Robolectric.buildActivity(Dashboard.class).setup()){
            Dashboard a=o.get();View root=a.findViewById(android.R.id.content);OneTest.layout(root,392,850);
            ArrayList<View> info=new ArrayList<>();
            root.findViewsWithText(info,"Справка и диагностика",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
            info.get(0).performClick();OneTest.waitUi();ListView list=latest().getListView();
            list.performItemClick(list.getAdapter().getView(0,null,list),0,0);OneTest.waitUi();
            AlertDialog d=latest();View view=render(d,358,790,"about");
            assertNotNull(OneTest.find(view,"Подробная информация"));
            String version=a.getPackageManager().getPackageInfo(a.getPackageName(),0).versionName;
            assertFalse(android.text.TextUtils.isEmpty(version));
            assertNotNull(OneTest.find(view,version));
            assertEquals(Fields.LABEL,((TextView)OneTest.find(view,"Версия")).getCurrentTextColor());
            assertTrue(OneTest.find(view,"Версия").getLeft()<OneTest.find(view,version).getLeft());
            d.findViewById(R.id.field_close).performClick();assertFalse(d.isShowing());
        }
    }
    @Test public void lightForm()throws Exception{
        try(org.robolectric.android.controller.ActivityController<LightActivity> o=Robolectric.buildActivity(LightActivity.class).setup()){
            LightActivity a=o.get();View root=a.findViewById(android.R.id.content);OneTest.layout(root,392,850);
            root.findViewWithTag("add").performClick();OneTest.waitUi();
            ListView list=latest().getListView();
            list.performItemClick(list.getAdapter().getView(0,null,list),0,0);OneTest.waitUi();
            AlertDialog d=latest();View view=d.getWindow().getDecorView();
            EditText addr=view.findViewWithTag("address"),name=view.findViewWithTag("nickname"),room=view.findViewWithTag("room");
            addr.setText("192.168.1.25");name.setText("Подсветка стола");room.setText("Гостиная");
            render(d,358,790,"led-form");
            assertEquals(addr.getId(),OneTest.find(view,"IP-адрес").getLabelFor());
            assertEquals(Fields.INK,addr.getCurrentTextColor());assertEquals(addr.getLeft(),name.getLeft());
            assertEquals(addr.getLeft(),room.getLeft());assertTrue(addr.getLeft()>0);
            assertTrue(room.getWidth()>room.getPaint().measureText("Гостиная"));
            addr.setText("invalid");d.getButton(-1).performClick();assertNotNull(addr.getError());assertTrue(d.isShowing());
            d.findViewById(R.id.field_close).performClick();assertFalse(d.isShowing());
        }
    }
    @Test public void narrowWifi()throws Exception{
        RuntimeEnvironment.setQualifiers("w320dp-h568dp-port-mdpi");RuntimeEnvironment.setFontScale(1.3f);
        try(org.robolectric.android.controller.ActivityController<WifiActivity> o=Robolectric.buildActivity(WifiActivity.class).setup()){
            WifiActivity a=o.get();View root=a.findViewById(android.R.id.content);OneTest.layout(root,320,568);
            root.findViewWithTag("create").performClick();AlertDialog d=latest();
            View view=render(d,290,525,"wifi-compact");
            EditText network=view.findViewWithTag("name"),password=view.findViewWithTag("secret");
            assertTrue(OneTest.find(view,"Имя сети (SSID)").getBottom()<=network.getTop());
            assertTrue(password.getTransformationMethod() instanceof android.text.method.PasswordTransformationMethod);
            assertTrue((d.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
            password.setText("samplefake");
            Spinner security=view.findViewWithTag("protection");
            TextView choice=(TextView)security.getSelectedView();
            assertEquals("WPA / WPA2 Personal",choice.getText().toString());
            assertTrue(choice.getLayout().getEllipsisCount(0)==0);security.performClick();OneTest.waitUi();
            AlertDialog picker=latest();View panel=render(picker,290,485,"choice-wifi");
            assertTrue((picker.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
            assertNotNull(OneTest.find(panel,"Тип защиты"));
            picker.cancel();OneTest.waitUi();assertTrue(d.isShowing());assertEquals(0,security.getSelectedItemPosition());
            assertEquals("samplefake",password.getText().toString());security.performClick();OneTest.waitUi();
            ListView options=latest().getListView();options.performItemClick(options.getAdapter().getView(2,null,options),2,2);
            OneTest.waitUi();OneTest.layout(view,290,525);
            assertEquals(0,password.length());assertEquals(View.GONE,password.getVisibility());
            assertEquals(0,((View)password.getParent()).getHeight());
            d.findViewById(R.id.field_close).performClick();assertFalse(d.isShowing());
        }
    }
}
