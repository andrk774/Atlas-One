package ru.volna;

import android.Manifest;
import android.os.Build;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;

/** Permission boundary and navigation on supported Android runtime levels. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,28,30,31,33,35,36},qualifiers="w320dp-h640dp-port-mdpi")
public class SpeakerApiTest {
    @Test public void nearbyIsOptInAndCanWorkOffline(){
        try(ActivityController<SpeakerDesk> c=Robolectric.buildActivity(SpeakerDesk.class).setup()){
            SpeakerDesk d=c.get();assertNull(d.scan);assertNull(d.checking);assertTrue(d.links.isEmpty());
            assertArrayEquals(Build.VERSION.SDK_INT<31?new String[]{Manifest.permission.ACCESS_FINE_LOCATION}:
                new String[]{Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_CONNECT},d.permissions());
            d.onRequestPermissionsResult(SpeakerDesk.PERMS,d.permissions(),new int[0]);
            assertNull(d.scan);assertTrue(d.search.contains("Нет доступа"));
            d.manual=12;d.typed="5.1.4";d.go(3);assertNull(d.checking);
            d.go(2);d.go(1);d.go(0);assertTrue(d.links.isEmpty());
            c.pause().stop();assertNull(d.scan);assertNull(d.checking);
        }
    }
}
