package ru.reliz;

import java.util.UUID;
import java.util.function.IntConsumer;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class Release492Test {
    static final String SOURCE="https://github.com/andrk774/Atlas-One";
    public static class Screen extends Main {
        IntConsumer click;
        String message;
        @Override void init(){}
        @Override void menu(String title,String[] items,IntConsumer cb){ click=cb; }
        @Override void confirm(String text,Runnable yes){message=text;}
        @Override void show(String title,String text){message=text;}
        @Override void say(String text){message=text;}
    }
    private static Screen screen(){
        Screen screen=Robolectric.buildActivity(Screen.class).setup().get();
        screen.prefs.edit().clear().apply();
        return screen;
    }
    private static JSONObject asset(String name)throws Exception{
        return new JSONObject().put("name",name).put("browser_download_url",SOURCE+"/releases/download/v0.49.1/"+name);
    }
    @Test public void offlineMenuKeepsRulePinAndVersionFloorEvenWhenCacheIsEmpty()throws Exception{
        Screen host=screen();
        String id=UUID.randomUUID().toString();
        host.prefs.edit().putInt("apk.rule."+SOURCE,2).putLong("apk.floor."+SOURCE,57)
            .putString("apk.pin."+SOURCE,"pinned").putString("apk."+id,new JSONObject().put("id",id).toString()).apply();
        new OfflineSet(host).show();
        host.click.accept(0);
        assertTrue(host.message,host.message.contains("Сначала загрузите"));
        assertFalse(host.prefs.contains("apk."+id));
        assertEquals(2,host.prefs.getInt("apk.rule."+SOURCE,0));
        assertEquals(57,host.prefs.getLong("apk.floor."+SOURCE,0));
        assertEquals("pinned",host.prefs.getString("apk.pin."+SOURCE,""));
    }
    @Test public void fallbackUsesPublishedTextManifestWhenGitHubDigestMissing()throws Exception{
        Screen host=screen();
        JSONArray files=new JSONArray().put(asset("SHA256SUMS.txt")).put(asset("Atlas-One-universal.apk").put("digest",JSONObject.NULL));
        host.assets(SOURCE,new JSONObject().put("assets",files));
        host.click.accept(0);
        assertTrue(host.message,host.message.contains("SHA256SUMS.txt"));
    }
    @Test public void publishedDigestWinsOverManifestAndOldNamesStillWork()throws Exception{
        Screen host=screen();
        JSONObject apk=asset("Atlas-One-universal.apk");
        JSONArray files=new JSONArray().put(asset("SHA256SUMS.txt")).put(asset("SHA256SUMS")).put(apk);
        JSONObject release=new JSONObject().put("assets",files);
        host.assets(SOURCE,release);
        host.click.accept(0);
        assertTrue(host.message,host.message.contains("в SHA256SUMS."));
        assertFalse(host.message.contains("SHA256SUMS.txt"));
        String digest=String.join("",java.util.Collections.nCopies(64,"b"));
        apk.put("digest","sha256:"+digest);
        host.assets(SOURCE,release);
        host.click.accept(0);
        assertTrue(host.message,host.message.contains(digest));
        assertFalse(host.message.contains("SHA256SUMS"));
    }
    @Test public void otherAttachmentsDoNotPromiseAndroidCompatibilityChecks()throws Exception{
        Screen host=screen();
        JSONArray files=new JSONArray().put(asset("Atlas-One-full.apk.001"));
        host.assets(SOURCE,new JSONObject().put("assets",files));
        host.click.accept(0);
        assertFalse(host.message,host.message.contains("проверим содержимое APK"));
        assertTrue(host.message,host.message.contains("част"));
    }
}
