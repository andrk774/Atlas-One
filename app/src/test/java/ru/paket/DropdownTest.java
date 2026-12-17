package ru.paket;

import android.graphics.*;
import android.app.AlertDialog;
import org.robolectric.shadows.ShadowDialog;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class DropdownTest {
    private void settle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(450,TimeUnit.MILLISECONDS);}
    private int exact(int n){return View.MeasureSpec.makeMeasureSpec(n,View.MeasureSpec.EXACTLY);}
    private AlertDialog popup(){
        settle();
        AlertDialog p=(AlertDialog)ShadowDialog.getLatestDialog();
        assertNotNull("Expected a dropdown",p);assertTrue(p.isShowing());
        assertNotNull(p.findViewById(ru.atlas.one.R.id.field_close));
        return p;
    }
    private ListView items(AlertDialog popup){
        View box=popup.getWindow().getDecorView();
        int w=popup.getWindow().getAttributes().width;
        assertTrue("Invalid dialog width "+w,w>0);
        int h=popup.getContext().getResources().getDisplayMetrics().heightPixels;
        box.measure(exact(w),View.MeasureSpec.makeMeasureSpec(h-32,View.MeasureSpec.AT_MOST));
        box.layout(0,0,w,box.getMeasuredHeight());
        ListView list=popup.getListView();
        assertNotNull(list);assertTrue(list.getChildCount()>0);
        for(int i=0;i<list.getChildCount();i++){
            TextView label=(TextView)list.getChildAt(i);
            assertNotNull(label.getCompoundDrawablesRelative()[0]);
            assertTrue(label.getHeight()>=48);
        }
        return list;
    }
    private void select(ListView list,int pos){
        if(pos<list.getFirstVisiblePosition() || pos>list.getLastVisiblePosition()){
            list.setSelectionFromTop(pos,0);settle();
        }
        View target=list.getChildAt(pos-list.getFirstVisiblePosition());
        assertNotNull("Visible menu item "+pos,target);
        list.performItemClick(target,pos,pos);settle();
    }
    private void frame(Main a,AlertDialog p,String name,int w,int h)throws Exception{
        if(System.getenv("SCREENSHOTS")==null)return;
        View base=a.findViewById(android.R.id.content);
        Bitmap bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);base.draw(canvas);
        if(p!=null){
            View box=p.getWindow().getDecorView();
            int x=(w-box.getWidth())/2,y=(h-box.getHeight())/2;
            assertTrue(x>=0 && x+box.getWidth()<=w);
            assertTrue(y>=0 && y+box.getHeight()<=h);
            canvas.drawColor(0xbd000000);
            canvas.translate(x,y);box.draw(canvas);
        }
        try(OutputStream out=new FileOutputStream(new File(System.getenv("SCREENSHOTS"),name+"-"+w+".png"))){
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out));
        }finally{bitmap.recycle();}
    }
    private void check(int w,int h)throws Exception{
        RuntimeEnvironment.setQualifiers("w"+w+"dp-h"+h+"dp-port-mdpi");
        try(ActivityController<Main> controller=Robolectric.buildActivity(Main.class).setup()){
            Main a=controller.get();a.scan++;settle();
            a.all.clear();
            String[] titles={"Атлас One","Волна","Кадр","Мост","Пакет","Релизы","Фраза","Читатель"};
            for(int i=0;i<titles.length;i++){
                Main.App item=new Main.App();item.title=titles[i];item.key=item.title;item.id="ru.example.app"+i;
                item.version="1.0";item.system=i%2==1;item.size=(i+2)*3145728L;a.all.add(item);
            }
            a.sorted=false;a.refresh();settle();
            View root=a.findViewById(android.R.id.content);
            root.measure(exact(w),exact(h));root.layout(0,0,w,h);
            a.filter.performClick();
            AlertDialog p=popup();ListView list=items(p);
            assertEquals(3,list.getCount());assertEquals(0,list.getCheckedItemPosition());
            assertTrue(a.filter.isActivated());select(list,2);
            assertFalse(p.isShowing());assertFalse(a.filter.isActivated());
            assertEquals(2,a.type);assertEquals("Системные",a.filter.getText().toString());
            assertEquals(4,a.shown.size());assertNotNull(a.filter.getCompoundDrawablesRelative()[2]);
            frame(a,null,"closed",w,h);
            assertEquals(1,a.filter.getLineCount());assertEquals(0,a.filter.getLayout().getEllipsisCount(0));
            a.filter.performClick();p=popup();list=items(p);assertEquals(2,list.getCheckedItemPosition());
            assertNotNull(((TextView)list.getChildAt(2)).getCompoundDrawablesRelative()[2]);
            assertNull(((TextView)list.getChildAt(0)).getCompoundDrawablesRelative()[2]);
            frame(a,p,"filter",w,h);
            p.dismiss();settle();assertEquals(2,a.type);
            a.order.performClick();p=popup();list=items(p);assertEquals(0,list.getCheckedItemPosition());
            select(list,1);assertTrue(a.bySize);assertEquals("Читатель",a.shown.get(0).title);
            a.order.performClick();p=popup();list=items(p);assertEquals(1,list.getCheckedItemPosition());
            assertEquals(1,a.order.getLineCount());assertEquals(0,a.order.getLayout().getEllipsisCount(0));
            frame(a,p,"sort",w,h);p.dismiss();settle();
            a.filter.performClick();list=items(popup());select(list,0);
            ListView apps=(ListView)a.body.getChildAt(a.body.getChildCount()-1);
            assertNotNull(apps.getChildAt(0));select(apps,0);p=popup();list=items(p);
            assertEquals(7,list.getCount());assertEquals(-1,list.getCheckedItemPosition());
            frame(a,p,"actions",w,h);
            select(list,5);p=popup();list=items(p);assertEquals(3,list.getCount());
            frame(a,p,"contents",w,h);
            p.dismiss();settle();
            int last=apps.getLastVisiblePosition();select(apps,last);
            p=popup();items(p);frame(a,p,"bottom",w,h);
            controller.pause().stop();assertFalse(p.isShowing());
        }
    }
    @Test public void keyboardAndResize()throws Exception{
        RuntimeEnvironment.setQualifiers("w640dp-h320dp-land-mdpi");
        try(ActivityController<Main> controller=Robolectric.buildActivity(Main.class).setup()){
            Main a=controller.get();settle();
            a.filter.performClick();AlertDialog p=popup();ListView list=items(p);
            frame(a,p,"landscape",640,320);
            p.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_ESCAPE));
            p.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_ESCAPE));
            settle();assertFalse(p.isShowing());assertEquals(0,a.type);assertFalse(a.filter.isActivated());
            a.order.performClick();p=popup();
            a.onConfigurationChanged(new android.content.res.Configuration(a.getResources().getConfiguration()));
            settle();assertFalse(p.isShowing());assertFalse(a.order.isActivated());assertFalse(a.bySize);
        }
    }
    @Test public void narrow()throws Exception{check(320,568);}
    @Test public void phone()throws Exception{check(392,800);}
}
