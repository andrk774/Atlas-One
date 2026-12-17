package ru.torrent;
import android.app.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AppearanceTest {
    void capture(View v,int w,int h,String name)throws Exception{
        Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(180,java.util.concurrent.TimeUnit.MILLISECONDS);
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);
        if(System.getenv("SCREENSHOTS")==null)return;
        Bitmap image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(image));
        try(OutputStream out=new FileOutputStream(new File(System.getenv("SCREENSHOTS"),name+".png"))){
            assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,out));
        }finally{image.recycle();}
    }
    private View find(View root,String title){
        ArrayList<View> matches=new ArrayList<>();
        root.findViewsWithText(matches,title,View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION|View.FIND_VIEWS_WITH_TEXT);
        assertFalse("missing "+title,matches.isEmpty());return matches.get(0);
    }
    @Test public void narrowLargeTextActions()throws Exception{
        RuntimeEnvironment.setQualifiers("w320dp-h568dp-port-mdpi");RuntimeEnvironment.setFontScale(1.3f);
        try(org.robolectric.android.controller.ActivityController<Torrents> owner=Robolectric.buildActivity(Torrents.class).setup()){
            Torrents a=owner.get();View root=a.findViewById(android.R.id.content);
            capture(root,320,568,"narrow-transfer");
            for(String title:new String[]{"Назад","Настройки передач","Серверы","Автоматизация","Папка"}){
                View control=find(root,title);assertTrue(title,control.isClickable());
                assertTrue("target "+title,control.getWidth()>=48&&control.getHeight()>=48);
                if(title.equals("Серверы"))assertEquals(title,1,((TextView)((LinearLayout)control).getChildAt(2)).getLineCount());
            }
            a.tools.automation();AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
            capture(d.getWindow().getDecorView(),320,568,"narrow-schedule");
            assertTrue(find(d.getWindow().getDecorView(),"Воскресенье").isClickable());d.dismiss();
        }finally{RuntimeEnvironment.setFontScale(1f);}
    }
    @Test public void emptyAndFeed()throws Exception{
        RuntimeEnvironment.setQualifiers("w392dp-h800dp-port-mdpi");
        try(org.robolectric.android.controller.ActivityController<Torrents> owner=Robolectric.buildActivity(Torrents.class).setup()){
            Torrents a=owner.get();View root=a.findViewById(android.R.id.content);
            capture(root,392,800,"empty-transfer");
            find(root,"Автоматизация").performClick();AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
            View panel=d.getWindow().getDecorView();View preview=find(panel,"Проверить ленту");
            capture(panel,392,800,"default-schedule");
            ViewParent parent=preview.getParent();while(parent!=null&&!(parent instanceof ScrollView))parent=parent.getParent();
            assertNotNull(parent);((ScrollView)parent).scrollTo(0,10000);
            capture(panel,392,800,"rss-filter");assertFalse(a.policy.prefs.getBoolean("rss",false));d.dismiss();
        }
    }
}
