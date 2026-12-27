package ru.atlas.one;
import android.app.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import androidx.core.graphics.ColorUtils;
import java.io.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w392dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Appearance31Test {
    private void theme(String choice){
        RuntimeEnvironment.getApplication().getSharedPreferences(OnePalette.PREFS,0).edit()
             .putString("theme",choice).putInt("motion",1).apply();
    }
    static void draw(View v,int w,int h,String name)throws Exception{
        OneTest.waitUi();OneTest.layout(v,w,h);
        v.getViewTreeObserver().dispatchOnGlobalLayout();
        OneTest.layout(v,w,h);
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        try{
            v.draw(new Canvas(b));
            int first=b.getPixel(0,0),visible=0;
            for(int y=0;y<h;y+=3)for(int x=0;x<w;x+=3)if(b.getPixel(x,y)!=first)visible++;
            assertTrue(name+" empty render",visible>500);
            String dir=System.getenv("ATLAS_GALLERY");
            if(dir!=null)try(OutputStream f=new FileOutputStream(new File(dir,name+".png"))){
                assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,f));
            }
        }finally{b.recycle();}
    }
    private void screen(Class<? extends Activity> cls,String id,int w,int h)throws Exception{
        try(org.robolectric.android.controller.ActivityController<? extends Activity> c=Robolectric.buildActivity(cls).setup()){
            Activity a=c.get();assertFalse(id,a.isFinishing());
            View root=a.findViewById(android.R.id.content);
            if(cls==Section.PACKAGE.screen){
                // Scanning runs on a real worker. Advancing the UI looper alone
                // can capture an empty loading page on a busy host.
                for(int attempt=0;attempt<150&&OneTest.find(root,"Сканирование…")!=null;attempt++){
                    Thread.sleep(20);
                    OneTest.waitUi();
                }
                assertNull(id+" scan timed out",OneTest.find(root,"Сканирование…"));
            }
            if(cls==Section.KNOWLEDGE.screen){
                // The SQLite result replaces the content view. Wait for the new hierarchy
                // before measuring it, then keep the usual nonempty-render assertion.
                OneTest.awaitLibrary(root,id);
            }
            draw(root,w,h,id);
        }
    }
    private void pages(String style,String prefix)throws Exception{
        int width=prefix.equals("large-")?320:392,height=prefix.equals("large-")?680:820;
        theme(style);
        org.robolectric.shadows.ShadowEnvironment.addExternalDir("primary");
        screen(Dashboard.class,prefix+"home",width,height);
        for(Section s:Section.values()){
            String id=prefix+s.name().toLowerCase(Locale.ROOT);
            if(s==Section.ROAD){
                org.robolectric.android.controller.ServiceController<ru.volna.Car> service=Robolectric.buildService(ru.volna.Car.class).create();
                try {
                    android.content.Intent i=new android.content.Intent(android.service.media.MediaBrowserService.SERVICE_INTERFACE);
                    Shadows.shadowOf(RuntimeEnvironment.getApplication()).setComponentNameAndServiceForBindService(
                      new android.content.ComponentName(service.get(),ru.volna.Car.class),service.get().onBind(i));
                    screen(s.screen,id,width,height);
                } finally {service.destroy();}
            }else screen(s.screen,id,width,height);
        }
        screen(Hub.class,prefix+"hub",width,height);screen(Peer.class,prefix+"peer",width,height);
        screen(RulesPage.class,prefix+"rules",width,height);screen(JavaCenter.class,prefix+"java",width,height);
    }
    @Test public void doubleText()throws Exception{RuntimeEnvironment.setQualifiers("w320dp-h680dp-port-mdpi");RuntimeEnvironment.setFontScale(2f);pages("Светлая","large-");}
    @Test public void light()throws Exception{pages("Светлая","day-");}
    @Test public void dark()throws Exception{pages("Тёмная","night-");}
    @Test public void oled()throws Exception{pages("AMOLED","oled-");}
    @Test public void dusk36()throws Exception{
        theme("Сумерки");
        RuntimeEnvironment.getApplication().getSharedPreferences(OnePalette.PREFS,0).edit()
            .putInt("accent",5).putInt("accentSeed",0xffb4a4ff).apply();
        screen(Dashboard.class,"dusk36-home",392,820);
        screen(ru.most.Main.class,"dusk36-nearby",392,820);
        screen(ru.volna.LightActivity.class,"dusk36-light",392,820);
    }
    @Test public void accents(){
        for(String mode:new String[]{"Тёмная","Светлая","AMOLED"}){
            theme(mode);
            OnePalette p=new OnePalette(RuntimeEnvironment.getApplication());
            for(Section s:Section.values()){
                int accent=Design.readable(s.tint,p.card);
                assertTrue(ColorUtils.calculateContrast(accent,p.card)>=4.5);
                assertTrue(ColorUtils.calculateContrast(OnePalette.foreground(accent),accent)>=4.5);
            }
        }
    }
    @Test public void narrowAndLargeText() throws Exception {
        theme("Светлая");
        RuntimeEnvironment.setQualifiers("w320dp-h620dp-port-mdpi");RuntimeEnvironment.setFontScale(1.35f);
        screen(Dashboard.class,"small-home",320,620);screen(Section.READER.screen,"small-reader",320,620);
        screen(Section.CAPTURE.screen,"small-capture",320,620);screen(Section.PACKAGE.screen,"small-package",320,620);
    }
    @Test public void compactFilterSwitchesViewAndKeepsSelection()throws Exception{
        theme("Тёмная");
        RuntimeEnvironment.setQualifiers("w320dp-h620dp-port-mdpi");RuntimeEnvironment.setFontScale(1.35f);
        try(org.robolectric.android.controller.ActivityController<Dashboard> c=Robolectric.buildActivity(Dashboard.class).setup()){
            View root=c.get().findViewById(android.R.id.content);
            OneTest.layout(root,320,620);
            TextView chip=root.findViewWithTag("compact-filter");assertNotNull(chip);
            assertTrue(chip.performClick());OneTest.waitUi();
            AlertDialog d=(AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();
            assertEquals(0,d.getListView().getCheckedItemPosition());
            ChoiceTest.choose(d,1);assertEquals("Избранное",chip.getText().toString());
            assertTrue(OneTest.find(root,"Все разделы").performClick());
            assertNotNull(root.findViewWithTag("FILES"));
        }
    }
    @Test public void lightKeepsSwatchColors(){
        theme("Светлая");
        try(org.robolectric.android.controller.ActivityController<ru.volna.LightActivity> c=Robolectric.buildActivity(ru.volna.LightActivity.class).setup()){
            View root=c.get().findViewById(android.R.id.content);OneTest.layout(root,392,820);
            root.getViewTreeObserver().dispatchOnGlobalLayout();
            Set<Integer> rgb=new HashSet<>();
            for(int i=0;i<7;i++){
                ViewGroup area=root.findViewWithTag("swatch"+i);
                android.graphics.drawable.GradientDrawable fill=(android.graphics.drawable.GradientDrawable)area.getChildAt(0).getBackground();
                assertTrue(rgb.add(fill.getColor().getDefaultColor()));
            }
        }
    }
    @Test public void tablet()throws Exception{
        theme("Тёмная");RuntimeEnvironment.setQualifiers("w960dp-h680dp-land-mdpi");
        screen(Dashboard.class,"tablet-home",960,680);screen(Section.BRIDGE.screen,"tablet-bridge",960,680);
    }
}
