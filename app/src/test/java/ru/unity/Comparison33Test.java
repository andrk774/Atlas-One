package ru.unity;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.Config;

@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class Comparison33Test {
    @Test public void serializedObjectsAndMissingDependency()throws Exception{
        android.app.Application app=RuntimeEnvironment.getApplication();
        File f=File.createTempFile("test-",".assets",app.getCacheDir());
        try(InputStream in=app.getAssets().open("lab/Rig.assets")){
            Files.copy(in,f.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        try(Catalog c=new Catalog(app.getCacheDir())){
            c.add(new Catalog.Source("scene.assets",f,null),true);c.scan((i,n,k)->{});
            BuildInventory first=BuildInventory.scan(c);
            assertTrue(first.files.keySet().stream().anyMatch(s->s.endsWith(".mat")));
            assertTrue(first.files.keySet().stream().anyMatch(s->s.endsWith(".texture2d")));
            assertTrue(first.missing.toString(),first.missing.isEmpty());
            c.objects.removeIf(a->a.type==28);
            assertFalse(BuildInventory.scan(c).missing.isEmpty());
        }finally{f.delete();}
    }
    @Test public void unityCacheTextures()throws Exception{
        File dir=RuntimeEnvironment.getApplication().getCacheDir();
        File f=File.createTempFile("cache-",".zip",dir);
        try(InputStream in=getClass().getResourceAsStream("/Atlas-UnityCache.zip")){
            Files.copy(in,f.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        try(Catalog c=new Catalog(dir)){
            c.local(f);c.scan((i,n,k)->{});
            BuildInventory first=BuildInventory.scan(c);
            assertEquals(28,first.files.size());
            assertFalse(first.files.containsValue("?"));
        }finally{f.delete();}
    }
}
