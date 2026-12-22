package ru.atlas.one;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class RoomControl34Test {
    @Test public void retainedMessageNeedsItsOwnTime()throws Exception{
        long now=1700000050000L;
        JSONObject payload=new JSONObject().put("retain",true);
        assertEquals("Давность неизвестна",RoomControl.age(payload,now));
        assertEquals("50 с назад",RoomControl.age(payload.put("ts",1700000000),now));
        assertEquals("Давность неизвестна",RoomControl.age(payload.put("ts",now+1),now));
    }
}
