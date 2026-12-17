package ru.atlas.one;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class DiagnosticsTest{
    @Test public void noNfc(){
        try(org.robolectric.android.controller.ActivityController<Dashboard> c=Robolectric.buildActivity(Dashboard.class).setup()){
            Dashboard a=c.get();
            Shadows.shadowOf(a.getPackageManager()).setSystemFeature(android.content.pm.PackageManager.FEATURE_NFC,false);
            Diagnostics d=new Diagnostics(a);
            assertEquals("Устройство не поддерживает NFC",d.nfcState());
            d.nfc();new Diagnostics(a).dependencies();
            assertNull(Shadows.shadowOf(a).getNextStartedActivity());
        }
    }
}
