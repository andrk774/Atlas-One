package ru.atlas.one;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.os.IBinder;
import android.view.ViewGroup;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import java.util.Locale;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.android.controller.ActivityController;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ThemeAudit {
    private void open(String theme, String id, Section section) throws Exception {
        RuntimeEnvironment.setQualifiers("w392dp-h780dp-port-mdpi");
        RuntimeEnvironment.getApplication().getSharedPreferences("atlas.one.launcher",0)
            .edit().putString("theme",theme).apply();
        org.robolectric.shadows.ShadowEnvironment.addExternalDir("primary");
        ServiceController<ru.volna.Car> service=null;
        if(section==Section.ROAD) {
            service=Robolectric.buildService(ru.volna.Car.class).create();
            IBinder binder=service.get().onBind(new Intent(android.service.media.MediaBrowserService.SERVICE_INTERFACE));
            assertNotNull(binder);
            Shadows.shadowOf(RuntimeEnvironment.getApplication()).setComponentNameAndServiceForBindService(
                new ComponentName(service.get(),ru.volna.Car.class),binder);
        }
        try(ActivityController<? extends Activity> c=Robolectric.buildActivity(section.screen).setup()){
            Activity a=c.get();
            OneTest.waitUi();
            assertFalse(section.label,a.isFinishing());
            ViewGroup root=a.findViewById(android.R.id.content);
            if(section==Section.KNOWLEDGE)OneTest.awaitLibrary(root,section.label);
            OneTest.layout(root,392,780);
            assertTrue(section.label,root.getChildCount()>0);
            assertTrue(section.label,root.getChildAt(0).getMeasuredHeight()>0);
            OneTest.picture(root,392,780,id+"-"+section.name().toLowerCase(Locale.ROOT));
        } finally { if(service!=null)service.destroy(); }
    }
    @Test public void light_FILES() throws Exception { open("Светлая","light",Section.FILES); }
    @Test public void dark_FILES() throws Exception { open("Тёмная","dark",Section.FILES); }
    @Test public void black_FILES() throws Exception { open("AMOLED","black",Section.FILES); }
    @Test public void light_MEDIA() throws Exception { open("Светлая","light",Section.MEDIA); }
    @Test public void dark_MEDIA() throws Exception { open("Тёмная","dark",Section.MEDIA); }
    @Test public void black_MEDIA() throws Exception { open("AMOLED","black",Section.MEDIA); }
    @Test public void light_PACKAGE() throws Exception { open("Светлая","light",Section.PACKAGE); }
    @Test public void dark_PACKAGE() throws Exception { open("Тёмная","dark",Section.PACKAGE); }
    @Test public void black_PACKAGE() throws Exception { open("AMOLED","black",Section.PACKAGE); }
    @Test public void light_CAPTURE() throws Exception { open("Светлая","light",Section.CAPTURE); }
    @Test public void dark_CAPTURE() throws Exception { open("Тёмная","dark",Section.CAPTURE); }
    @Test public void black_CAPTURE() throws Exception { open("AMOLED","black",Section.CAPTURE); }
    @Test public void light_BRIDGE() throws Exception { open("Светлая","light",Section.BRIDGE); }
    @Test public void dark_BRIDGE() throws Exception { open("Тёмная","dark",Section.BRIDGE); }
    @Test public void black_BRIDGE() throws Exception { open("AMOLED","black",Section.BRIDGE); }
    @Test public void light_PHRASE() throws Exception { open("Светлая","light",Section.PHRASE); }
    @Test public void dark_PHRASE() throws Exception { open("Тёмная","dark",Section.PHRASE); }
    @Test public void black_PHRASE() throws Exception { open("AMOLED","black",Section.PHRASE); }
    @Test public void light_RELEASES() throws Exception { open("Светлая","light",Section.RELEASES); }
    @Test public void dark_RELEASES() throws Exception { open("Тёмная","dark",Section.RELEASES); }
    @Test public void black_RELEASES() throws Exception { open("AMOLED","black",Section.RELEASES); }
    @Test public void light_READER() throws Exception { open("Светлая","light",Section.READER); }
    @Test public void dark_READER() throws Exception { open("Тёмная","dark",Section.READER); }
    @Test public void black_READER() throws Exception { open("AMOLED","black",Section.READER); }
    @Test public void light_DISK() throws Exception { open("Светлая","light",Section.DISK); }
    @Test public void dark_DISK() throws Exception { open("Тёмная","dark",Section.DISK); }
    @Test public void black_DISK() throws Exception { open("AMOLED","black",Section.DISK); }
    @Test public void light_ROUTE() throws Exception { open("Светлая","light",Section.ROUTE); }
    @Test public void dark_ROUTE() throws Exception { open("Тёмная","dark",Section.ROUTE); }
    @Test public void black_ROUTE() throws Exception { open("AMOLED","black",Section.ROUTE); }
    @Test public void light_ROAD() throws Exception { open("Светлая","light",Section.ROAD); }
    @Test public void dark_ROAD() throws Exception { open("Тёмная","dark",Section.ROAD); }
    @Test public void black_ROAD() throws Exception { open("AMOLED","black",Section.ROAD); }
    @Test public void light_LUMEN() throws Exception { open("Светлая","light",Section.LUMEN); }
    @Test public void dark_LUMEN() throws Exception { open("Тёмная","dark",Section.LUMEN); }
    @Test public void black_LUMEN() throws Exception { open("AMOLED","black",Section.LUMEN); }
    @Test public void light_LAB() throws Exception { open("Светлая","light",Section.LAB); }
    @Test public void dark_LAB() throws Exception { open("Тёмная","dark",Section.LAB); }
    @Test public void black_LAB() throws Exception { open("AMOLED","black",Section.LAB); }
    @Test public void light_TORRENT() throws Exception { open("Светлая","light",Section.TORRENT); }
    @Test public void dark_TORRENT() throws Exception { open("Тёмная","dark",Section.TORRENT); }
    @Test public void black_TORRENT() throws Exception { open("AMOLED","black",Section.TORRENT); }
    @Test public void light_WIFI() throws Exception { open("Светлая","light",Section.WIFI); }
    @Test public void dark_WIFI() throws Exception { open("Тёмная","dark",Section.WIFI); }
    @Test public void black_WIFI() throws Exception { open("AMOLED","black",Section.WIFI); }
    @Test public void light_LIGHT() throws Exception { open("Светлая","light",Section.LIGHT); }
    @Test public void dark_LIGHT() throws Exception { open("Тёмная","dark",Section.LIGHT); }
    @Test public void black_LIGHT() throws Exception { open("AMOLED","black",Section.LIGHT); }
    @Test public void light_DEVICES() throws Exception { open("Светлая","light",Section.DEVICES); }
    @Test public void dark_DEVICES() throws Exception { open("Тёмная","dark",Section.DEVICES); }
    @Test public void black_DEVICES() throws Exception { open("AMOLED","black",Section.DEVICES); }
    @Test public void light_AI() throws Exception { open("Светлая","light",Section.AI); }
    @Test public void dark_AI() throws Exception { open("Тёмная","dark",Section.AI); }
    @Test public void black_AI() throws Exception { open("AMOLED","black",Section.AI); }
    @Test public void light_KNOWLEDGE() throws Exception { open("Светлая","light",Section.KNOWLEDGE); }
    @Test public void dark_KNOWLEDGE() throws Exception { open("Тёмная","dark",Section.KNOWLEDGE); }
    @Test public void black_KNOWLEDGE() throws Exception { open("AMOLED","black",Section.KNOWLEDGE); }
}
