package ru.volna;

import android.content.*;
import android.media.AudioManager;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class Headphones33Test {
    @Test public void disconnectCancelsAutomaticPlaybackAndKeepsBothDevicesIndependent(){
        Player host=Robolectric.buildActivity(Player.class).get();
        host.cast=new Cast(host);
        host.cast.resumeAfterSettings=true;
        String one=Extras.bluetoothId("AB:01:02:03:04:05");
        String two=Extras.bluetoothId("AB:01:02:03:04:06");
        SharedPreferences db=host.prefs();
        db.edit().putString(Extras.binding(one),"Спорт").putString(Extras.binding(two),"Кино")
            .putInt("delayСпорт",70).putInt("delayКино",-40)
            .putString("eq:Спорт","[6]").putString("eq:Кино","[-3]").apply();
        host.noisy.onReceive(host,new Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
        assertFalse(host.cast.resumeAfterSettings);
        assertTrue(host.routePaused);
        for(String device:new String[]{one,two,one}){
            String profile=Extras.resolveProfile(db,device);
            assertEquals(device.equals(one)?70:-40,db.getInt("delay"+profile,0));
            assertEquals(device.equals(one)?6:-3,new AudioTuning(db,profile).bands[0]);
        }
    }
}
