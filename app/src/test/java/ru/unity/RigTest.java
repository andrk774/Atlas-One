package ru.unity;
import java.io.*;
import java.nio.file.Files;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.Config;
@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class RigTest {
    @Test public void actualBundleAndKeyframes()throws Exception{
        android.app.Application app=RuntimeEnvironment.getApplication();
        File file=new File(app.getCacheDir(),"rig.assets");
        try(InputStream in=app.getAssets().open("lab/Rig.assets")){Files.copy(in,file.toPath());}
        try(Catalog catalog=new Catalog(app.getCacheDir())){
            catalog.add(new Catalog.Source("rig.assets",file,null),true);catalog.scan((i,j,k)->{});
            Catalog.Asset renderer=catalog.objects.stream().filter(a->a.type==137).findFirst().get();
            String links=MaterialInfo.links(catalog,renderer);
            for(String link:new String[]{"Mesh (","Texture2D (","Material (","Transform (","Mint","_MainTex"})
                assertTrue(links,links.contains(link));
            Catalog.Asset turn=catalog.objects.stream().filter(a->a.type==74).findFirst().get();
            Scene.Clip clip=new Scene.Clip(catalog.bytes(turn));
            Scene.Curve curve=clip.tracks.get("").get(0);
            for(int i=0;i<=8;i++){
                float[] pose=new float[4];curve.sample(i/2f,pose);
                assertEquals(i*45,pose[1],.0001);
            }
            renderer.version="2019.4";
            assertTrue(MaterialInfo.links(catalog,renderer).contains("не поддерживается"));
        }finally{file.delete();}
    }
}
