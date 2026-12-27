package ru.atlas.one;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class OneTest {
    static void layout(View root,int w,int h) {
        root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        root.layout(0,0,w,h);
    }
    static void picture(View root, int w,int h,String id) throws Exception {
        String dir=System.getenv("SCREENSHOTS");
        if(dir==null)return;
        Bitmap image=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        try(FileOutputStream dst=new FileOutputStream(new File(dir,id+".png"))){
            root.draw(new Canvas(image));
            assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,dst));
        }finally{image.recycle();}
    }
    static void waitUi(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(450,TimeUnit.MILLISECONDS);}
    static View find(View v,String name){
        if(name==null&&v instanceof EditText)return v;
        if(v instanceof TextView&&((TextView)v).getText().toString().equals(name))return v;
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++){
                View item=find(group.getChildAt(i),name);
                if(item!=null)return item;
            }
        }
        return null;
    }
    private void preview(int w,int h,float scale,String id) throws Exception{
        RuntimeEnvironment.setQualifiers("w"+w+"dp-h"+h+"dp-"+(w>h?"land":"port")+"-mdpi");
        RuntimeEnvironment.setFontScale(scale);
        try(org.robolectric.android.controller.ActivityController<Dashboard> c=Robolectric.buildActivity(Dashboard.class).setup()){
            View root=c.get().findViewById(android.R.id.content);
            waitUi();layout(root,w,h);
            for(Section s:Section.values()){
                View tile=root.findViewWithTag(s.name());
                assertNotNull(s.name(),tile);assertTrue(tile.getWidth()>=48&&tile.getHeight()>=48);
                assertTrue(s.name(),((TextView)find(tile,s.label)).getLineCount()<=2);
            }
            picture(root,w,h,id);
        }
    }
    @Test public void phone() throws Exception{preview(392,780,1f,"phone");}
    @Test public void narrow() throws Exception{preview(320,568,1.35f,"narrow");}
    @Test public void tablet() throws Exception{preview(800,600,1f,"tablet");}
    @Test public void landscape() throws Exception{preview(760,360,1f,"wide");}
    @Test public void shortcuts(){
        try(org.robolectric.android.controller.ActivityController<Dashboard> c=Robolectric.buildActivity(Dashboard.class).setup()){
            Dashboard a=c.get(); View root=a.findViewById(android.R.id.content);
            org.robolectric.shadows.ShadowActivity shadow=Shadows.shadowOf(a);
            assertNull(shadow.getNextStartedActivity());
            assertNull(shadow.getLastRequestedPermission());
            assertEquals(19,Section.values().length);
            for(Section s:Section.values()){
                assertTrue(root.findViewWithTag(s.name()).performClick());
                Intent intent=shadow.getNextStartedActivity();
                assertEquals(new ComponentName("ru.atlas.one",s.screen.getName()),intent.getComponent());
                assertNotNull(a.getPackageManager().resolveActivity(intent,0));
            }
            find(root,"Недавние").performClick();assertNotNull(root.findViewWithTag("FILES"));
            find(root,"Все 19").performClick();
            EditText edit=(EditText)find(root,null);edit.setText("  РАДИО  IPTV ");
            assertNotNull(root.findViewWithTag("MEDIA"));assertNull(root.findViewWithTag("FILES"));
            root.findViewWithTag("MEDIA").performLongClick();edit.setText("");find(root,"Избранное").performClick();
            assertNull(root.findViewWithTag("FILES"));assertNotNull(root.findViewWithTag("MEDIA"));
            c.recreate();root=c.get().findViewById(android.R.id.content);
            assertNull(root.findViewWithTag("FILES"));assertNotNull(root.findViewWithTag("MEDIA"));
            root.findViewWithTag("MEDIA").performLongClick();assertNull(root.findViewWithTag("MEDIA"));
        }
    }
    static void awaitLibrary(View root,String id)throws Exception{
        for(int n=0;n<250 && find(root,"МОЯ БИБЛИОТЕКА")==null;n++){
            Thread.sleep(20);waitUi();
        }
        assertNotNull(id+" library did not open",find(root,"МОЯ БИБЛИОТЕКА"));
    }
    private void launch(Section s) throws Exception{
        RuntimeEnvironment.setQualifiers("w392dp-h780dp-port-mdpi");
        org.robolectric.shadows.ShadowEnvironment.addExternalDir("primary");
        try(org.robolectric.android.controller.ActivityController<? extends Activity> c=Robolectric.buildActivity(s.screen).setup()){
            Activity a=c.get();waitUi();assertFalse(s.label,a.isFinishing());
            ViewGroup root=a.findViewById(android.R.id.content);
            if(s==Section.KNOWLEDGE)awaitLibrary(root,s.label);
            if(s==Section.AI)assertNotNull(s.label,find(root,"Студия кода"));
            if(s==Section.DEVICES)assertNotNull(s.label,find(root,"Без ПК"));
            layout(root,392,780);
            assertTrue(s.label,root.getChildCount()>0);
            assertEquals("ru.atlas.one",a.getPackageName());
            assertTrue(s.label,root.getChildAt(0).getMeasuredHeight()>0);
            picture(root,392,780,s.name().toLowerCase(Locale.ROOT));
            System.out.println("OPEN "+s.label+" "+a.getClass().getName());
        }
    }
    @Test public void openDEVICES() throws Exception{launch(Section.DEVICES);}
    @Test public void openAI() throws Exception{launch(Section.AI);}
    @Test public void openKNOWLEDGE() throws Exception{launch(Section.KNOWLEDGE);}
    @Test public void openFILES() throws Exception{launch(Section.FILES);}
    @Test public void openMEDIA() throws Exception{launch(Section.MEDIA);}
    @Test public void openPACKAGE() throws Exception{launch(Section.PACKAGE);}
    @Test public void openCAPTURE() throws Exception{launch(Section.CAPTURE);}
    @Test public void openBRIDGE() throws Exception{launch(Section.BRIDGE);}
    @Test public void openPHRASE() throws Exception{launch(Section.PHRASE);}
    @Test public void openRELEASES() throws Exception{launch(Section.RELEASES);}
    @Test public void openREADER() throws Exception{launch(Section.READER);}
    @Test public void openDISK() throws Exception{launch(Section.DISK);}
    @Test public void openROUTE() throws Exception{launch(Section.ROUTE);}
    @Test public void openROAD() throws Exception{
        // Robolectric does not autostart a local bound service. Attach its actual Binder.
        org.robolectric.android.controller.ServiceController<ru.volna.Car> service=Robolectric.buildService(ru.volna.Car.class).create();
        try {
            Intent intent=new Intent(android.service.media.MediaBrowserService.SERVICE_INTERFACE);
            IBinder binder=service.get().onBind(intent);
            assertNotNull(binder);
            Shadows.shadowOf(RuntimeEnvironment.getApplication()).setComponentNameAndServiceForBindService(
                new ComponentName(service.get(),ru.volna.Car.class),binder);
            launch(Section.ROAD);
        } finally { service.destroy(); }
    }
    @Test public void openLIGHT() throws Exception{launch(Section.LIGHT);}
    @Test public void openWIFI() throws Exception{launch(Section.WIFI);}
    @Test public void openLAB() throws Exception{launch(Section.LAB);}
    @Test public void openTORRENT() throws Exception{launch(Section.TORRENT);}
    @Test public void openLUMEN() throws Exception{launch(Section.LUMEN);}
}
