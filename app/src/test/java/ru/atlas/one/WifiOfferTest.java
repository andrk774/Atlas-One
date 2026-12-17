package ru.atlas.one;

import android.app.Application;
import android.content.*;
import android.content.pm.*;
import android.provider.Settings;
import android.net.wifi.WifiNetworkSuggestion;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={30,35,36})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class WifiOfferTest {
    private final Application app=RuntimeEnvironment.getApplication();
    private void handler(boolean system){
        ResolveInfo r=new ResolveInfo();
        r.isDefault=true;r.activityInfo=new ActivityInfo();
        r.activityInfo.packageName="test.settings";r.activityInfo.name="test.settings.AddNetwork";
        r.activityInfo.applicationInfo=new ApplicationInfo();
        r.activityInfo.applicationInfo.packageName=r.activityInfo.packageName;
        r.activityInfo.exported=true;
        if(system)r.activityInfo.applicationInfo.flags|=ApplicationInfo.FLAG_SYSTEM;
        Shadows.shadowOf(app.getPackageManager()).addResolveInfoForIntent(new Intent(Settings.ACTION_WIFI_ADD_NETWORKS),r);
    }
    @Test public void noHandler(){
        try{WifiCode.Android11.add(app,new WifiCode("Test","nopass","",false));fail();}
        catch(ActivityNotFoundException expected){}
    }
    @Test public void rejectsOrdinaryHandler(){
        handler(false);
        try{WifiCode.Android11.add(app,new WifiCode("Test","WPA","sample12",false));fail();}
        catch(ActivityNotFoundException expected){}
    }
    @Test public void onlyExplicitSystemHandler(){
        handler(true);
        for(String type:new String[]{"nopass","WPA","SAE"}){
            Intent i=WifiCode.Android11.add(app,new WifiCode("Test",type,type.equals("nopass")?"":"sample12",true));
            assertEquals(Settings.ACTION_WIFI_ADD_NETWORKS,i.getAction());
            assertEquals("test.settings",i.getComponent().getPackageName());
            assertEquals(1,i.getExtras().size());
            java.util.ArrayList<WifiNetworkSuggestion> networks=i.getParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST);
            assertEquals(1,networks.size());assertEquals("Test",networks.get(0).getSsid());
        }
    }
}
