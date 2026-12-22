package ru.volna;

import android.content.Context;
import java.io.IOException;
import java.util.*;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class LightBatch33Test {
    @Test public void retrySkipsConfirmedRemovedAndNewDevicesEvenIfPostEchoesTheCommand() throws Exception {
        Context ctx=RuntimeEnvironment.getApplication();
        LightStore store=new LightStore(ctx);
        String a="10.0.0.1",b="10.0.0.2",c="10.0.0.3";
        for(String ip:Arrays.asList(a,b,c))store.put(ip,ip,"Зал");
        LightBatch batch=new LightBatch("*",store.targets("*"),LedBle.ON,LightScene.initial());
        batch.run(ctx,store,(ip,request)->{
            if(request!=null)return request;
            if(c.equals(ip))throw new IOException();
            return new JSONObject().put("on",a.equals(ip));
        });
        assertFalse(batch.confirmed());
        assertTrue(batch.canRetry());
        store.remove(c);
        store.put("10.0.0.4","Новая","Зал");
        List<String> writes=new ArrayList<>();
        batch.run(ctx,store,(ip,request)->{
            if(request!=null)writes.add(ip);
            return new JSONObject().put("on",true);
        });
        assertEquals(Collections.singletonList(b),writes);
        assertFalse(batch.canRetry());
        assertFalse(batch.confirmed());
    }
}
