package ru.volna;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioDeviceInfo;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,31,35})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class PeripheralTest {
    @Test public void noIrAndClosedPanel(){
        Context ctx=RuntimeEnvironment.getApplication();
        Shadows.shadowOf(ctx.getPackageManager()).setSystemFeature(PackageManager.FEATURE_CONSUMER_IR,false);
        assertFalse(LedRemote.supported(ctx));
        try(org.robolectric.android.controller.ActivityController<Home> owner=Robolectric.buildActivity(Home.class).setup()){
            Home h=owner.get();h.openAudioCenter();
            AudioCenter panel=h.center;
            panel.select(1);panel.charges.put(8,66);
            panel.devices.onAudioDevicesAdded(new AudioDeviceInfo[0]);
            panel.dismiss();
            assertTrue(panel.charges.isEmpty());assertFalse(panel.listening);
            assertFalse(panel.battery.busy());
        }
    }
}
