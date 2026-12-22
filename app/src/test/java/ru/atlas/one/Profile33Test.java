package ru.atlas.one;
import android.content.*;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class Profile33Test {
    final Context ctx=RuntimeEnvironment.getApplication();
    final SharedPreferences home=ctx.getSharedPreferences(SettingsTransfer.HOME,0);
    @Test public void fiveSteps(){
        for(int i=1;i<=6;i++)LayoutProfiles.before(home).putInt("color.FILES",0xff000000+i).apply();
        for(int i=5;i>=1;i--){assertTrue(LayoutProfiles.restore(home,-1));assertEquals(0xff000000+i,home.getInt("color.FILES",0));}
        assertFalse(LayoutProfiles.restore(home,-1));
        for(int i=2;i<=6;i++){assertTrue(LayoutProfiles.restore(home,-2));assertEquals(0xff000000+i,home.getInt("color.FILES",0));}
        assertFalse(LayoutProfiles.restore(home,-2));
    }
    @Test public void perProfile(){
        LayoutProfiles.before(home).putBoolean("hide.FILES",true).apply();
        assertTrue(LayoutProfiles.restore(home,1));
        assertFalse(LayoutProfiles.restore(home,-1));
        assertTrue(LayoutProfiles.restore(home,0));
        assertTrue(LayoutProfiles.restore(home,-1));assertFalse(home.contains("hide.FILES"));
        home.edit().putBoolean("layout.lock",true).apply();assertFalse(LayoutProfiles.restore(home,-2));
        home.edit().putBoolean("layout.lock",false).apply();
        LayoutProfiles.before(home).putBoolean("hide.MEDIA",true).apply();
        assertFalse(LayoutProfiles.restore(home,-2));
    }
}
