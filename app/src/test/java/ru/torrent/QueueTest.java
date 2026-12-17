package ru.torrent;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
import android.content.*;
import android.net.Uri;
import java.io.*;
import java.nio.file.Files;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class QueueTest {
    private final Context context=RuntimeEnvironment.getApplication();
    private static final String ONE="aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private Engine.Meta sample(){return new Engine.Meta(ONE,"Example",1,3,null);}
    @Test public void previousStateAndCompletion()throws Exception{
        Jobs store=new Jobs(context);
        store.add(sample(),null,new byte[]{1,2,3});
        Jobs.Item first=store.get(ONE);first.have=1;store.save(first);
        Jobs reopened=new Jobs(context);
        assertEquals(1,reopened.get(ONE).have);assertFalse(reopened.get(ONE).done);
        File dir=Jobs.child(store.staging,ONE);assertTrue(dir.mkdirs());
        Files.write(new File(dir,"data").toPath(),new byte[]{10,11,12});
        reopened.complete(first);assertTrue(store.get(ONE).done);
        store.forget(ONE);assertNull(store.get(ONE));
        assertArrayEquals(new byte[]{10,11,12},Files.readAllBytes(new File(store.downloads,ONE+"/data").toPath()));
    }
    @Test public void duplicatesAndPathSafety()throws Exception{
        assertFalse(Jobs.valid("../bad"));assertTrue(Jobs.valid(ONE));
        Jobs store=new Jobs(context);
        assertThrows(IOException.class,()->Jobs.child(store.staging,"../escape"));
        store.add(sample(),null,new byte[]{1,2,3});
        assertThrows(IOException.class,()->store.add(sample(),null,new byte[]{4,5,6}));
        assertEquals(1,store.list().size());
    }
    @Test public void descriptorsHaveLimits(){
        assertThrows(IOException.class,()->Jobs.read(new ByteArrayInputStream(new byte[Engine.MAX_META+1])));
        assertThrows(IOException.class,()->Engine.parse("https://example.org",null));
        assertThrows(IOException.class,()->Engine.parse(null,new byte[]{1,2,3}));
    }
    @Test public void canHandleMagnetAndFile()throws Exception{
        for(Intent i:new Intent[]{new Intent(Intent.ACTION_VIEW,Uri.parse("magnet:?xt=urn:btih:"+ONE)),
            new Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://example/1"),"application/x-bittorrent")}){
            i.setPackage("ru.atlas.one");assertEquals("ru.torrent.Torrents",context.getPackageManager().resolveActivity(i,0).activityInfo.name);
        }
        assertFalse(context.getPackageManager().getServiceInfo(new ComponentName(context,Transfer.class),0).exported);
    }
}
