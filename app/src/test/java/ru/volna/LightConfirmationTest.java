package ru.volna;

import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class LightConfirmationTest {
    @Test public void unchangedBrightnessAndColorCannotHideAnOldEffectOrOffState() throws Exception {
        JSONObject wanted=LightScene.initial().effect(3).wled();
        JSONObject observed=new JSONObject(wanted.toString());
        observed.put("on",false);
        assertFalse(LightScene.confirmed(wanted,observed));
        observed.put("on",true).getJSONObject("seg").put("fx",0);
        assertFalse(LightScene.confirmed(wanted,observed));
        observed.getJSONObject("seg").put("fx",11).put("sx",1);
        assertFalse(LightScene.confirmed(wanted,observed));
    }
}
