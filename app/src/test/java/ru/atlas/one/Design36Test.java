package ru.atlas.one;
import android.app.*;
import android.graphics.*;
import android.net.wifi.ScanResult;
import androidx.core.graphics.ColorUtils;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,35})
public class Design36Test {
    @Test public void readableDynamicThemes() {
        Application app=RuntimeEnvironment.getApplication();
        for(String theme:new String[]{"Сумерки","Светлая","Тёмная","AMOLED"})
            for(int seed:new int[]{Color.WHITE,Color.BLACK,Color.RED,Color.YELLOW,Color.BLUE,0xff887766})
                for(int accent:new int[]{4,5}){
                    OnePalette p=new OnePalette(app,theme,accent,seed);
                    assertTrue(ColorUtils.calculateContrast(p.accent,p.card)>=4.5);
                    assertTrue(ColorUtils.calculateContrast(p.accent,p.window)>=4.5);
                    assertTrue(ColorUtils.calculateContrast(p.muted,p.card)>=4.5);
                    if(theme.equals("AMOLED"))assertEquals(Color.BLACK,p.window);
                }
        assertTrue(SettingsTransfer.valid("accentSeed",Color.RED,true));
        assertTrue(SettingsTransfer.valid("theme","Сумерки",true));
    }
    @Test public void frequenciesUseWidthsAndFreshness(){
        assertTrue(ChannelSurvey.overlaps(2412,20,2427,20));
        assertFalse(ChannelSurvey.overlaps(2412,20,2432,20));
        assertTrue(ChannelSurvey.overlaps(5180,20,5210,80));
        ScanResult same=new ScanResult(),stale=new ScanResult(),near=new ScanResult();
        stale.frequency=same.frequency=2412;near.frequency=2427;
        same.timestamp=near.timestamp=199000000;stale.timestamp=30000000;
        String text=ChannelSurvey.report(Arrays.asList(same,stale,near),2412,200000);
        assertTrue(text,text.contains("2 из 2"));
    }
}
