package ru.atlas.one;

import android.app.AlertDialog;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.lang.reflect.*;
import java.time.Duration;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.json.JSONObject;
import ru.torrent.DownloadPage;
import ru.tools.Downloads;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
@LooperMode(LooperMode.Mode.PAUSED)
public class State37Test {
    private static void fields(View v,List<EditText> buffer){
        if(v instanceof EditText)buffer.add((EditText)v);
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)fields(((ViewGroup)v).getChildAt(i),buffer);
    }
    @Test public void lockDetachesAndClearsFields()throws Exception{
        try(var screen=Robolectric.buildActivity(Hub.class).setup()){
            Hub activity=screen.get();
            Field field=Hub.class.getDeclaredField("vault");field.setAccessible(true);
            Vault vault=(Vault)field.get(activity);
            Method edit=Vault.class.getDeclaredMethod("edit",String.class,JSONObject.class);edit.setAccessible(true);
            Field dialog=Vault.class.getDeclaredField("active");dialog.setAccessible(true);
            for(boolean timeout:new boolean[]{true,false}){
                edit.invoke(vault,"sample",new JSONObject().put("name","Example").put("login","Demo").put("value","Fake test value"));
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                AlertDialog d=(AlertDialog)dialog.get(vault);
                assertNotNull(d);assertTrue(d.isShowing());
                assertNotEquals(0,d.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE);
                List<EditText> edits=new ArrayList<>();fields(d.getWindow().getDecorView(),edits);
                assertEquals(3,edits.size());
                for(EditText e:edits){assertFalse(e.isSaveEnabled());assertTrue(e.length()>0);}
                if(timeout)Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(61));
                else screen.pause().stop();
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                assertFalse(d.isShowing());assertNull(dialog.get(vault));
                for(EditText e:edits)assertEquals(0,e.length());
            }
        }
    }
    @Test public void filterRestoredAndInvalidIndexRejected()throws Exception{
        Field filter=DownloadPage.class.getDeclaredField("filter");filter.setAccessible(true);
        for(int value:new int[]{1,2,3,-1}){
            Bundle bundle=new Bundle();bundle.putInt("source.filter",value);
            try(var activity=Robolectric.buildActivity(DownloadPage.class).create(bundle).start().resume().visible()){
                int expected=value<0||value>2?0:value;
                assertEquals(expected,filter.getInt(activity.get()));
                Bundle state=new Bundle();activity.saveInstanceState(state);
                assertEquals(expected,state.getInt("source.filter",-1));
            }
        }
    }
    private static Object key(String link,String file)throws Exception{
        return Downloads.run("HTTPS",file,link,1,()->Downloads.list().get(0).progressKey());
    }
    @Test public void identityForRetryDoesNotExposeSignedQuery()throws Exception{
        String link="https://example.org/name.apk?token=local-test";
        Object id=key(link,"file.apk");
        assertEquals(id,key(link,"file.apk"));
        assertNotEquals(id,key(link,"second.apk"));
        assertNotEquals(id,key(link+"2","file.apk"));
        assertFalse(id.toString().contains("local-test"));
    }
}
