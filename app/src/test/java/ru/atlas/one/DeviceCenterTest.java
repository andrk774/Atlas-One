package ru.atlas.one;
import android.net.Uri;
import android.view.WindowManager;
import android.webkit.WebView;
import android.view.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
@Config(sdk={26,28,35,36})
public class DeviceCenterTest {
    @Test public void localContentOnly(){
        assertTrue(DeviceCenter.local(Uri.parse("http://127.0.0.1:8765/center")));
        for(String target:new String[]{"https://example.org","http://127.0.0.1:8765@other/","file:///etc","http://127.0.0.1:9876"})assertFalse(DeviceCenter.local(Uri.parse(target)));
        assertNull(DeviceCenter.asset("/../index.html"));assertEquals("panel.js",DeviceCenter.asset("/panel.js"));
        assertTrue(Section.DEVICES.matches("adb тесты"));
    }
    @Test public void panelIsPrivate() throws Exception{
        try(org.robolectric.android.controller.ActivityController<DeviceCenter> c=Robolectric.buildActivity(DeviceCenter.class).setup()){
            DeviceCenter a=c.get();
            ViewGroup root=a.findViewById(android.R.id.content);
            ViewGroup panel=(ViewGroup)root.getChildAt(0);
            WebView v=null;
            for(int i=0;i<panel.getChildCount();i++)if(panel.getChildAt(i) instanceof WebView)v=(WebView)panel.getChildAt(i);
            assertNotNull(v);
            assertEquals(DeviceCenter.ORIGIN+"/center",v.getUrl());
            assertFalse(v.getSettings().getAllowFileAccess());assertFalse(v.getSettings().getAllowContentAccess());
            assertTrue((a.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
            assertFalse(a.getPackageManager().getActivityInfo(a.getComponentName(),0).exported);
        }
    }
}
