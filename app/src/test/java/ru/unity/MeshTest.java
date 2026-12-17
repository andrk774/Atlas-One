package ru.unity;
import android.app.*;
import android.content.*;
import android.view.*;
import android.os.*;
import java.io.*;
import java.util.*;
import java.nio.file.Files;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import ru.lab.LabTest;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MeshTest {
    @Test public void prismAndTurn()throws Exception{
        RuntimeEnvironment.setQualifiers("w392dp-h800dp-port-mdpi");
        try(org.robolectric.android.controller.ActivityController<TextureActivity> c=Robolectric.buildActivity(TextureActivity.class).setup()){
            TextureActivity a=c.get();File f=new File(a.getCacheDir(),"prism.assets");
            try(InputStream in=a.getAssets().open("lab/Prism.assets")){Files.copy(in,f.toPath());}
            try(Catalog catalog=new Catalog(a.getCacheDir())){
                catalog.local(f);catalog.scan((n,total,found)->{});
                assertEquals(2,catalog.objectCount);assertEquals(0,catalog.failed);
                Catalog.Asset model=catalog.objects.get(0),motion=catalog.objects.get(1);
                assertEquals(43,model.type);assertEquals(74,motion.type);
                byte[] bytes=catalog.bytes(model);Scene.Mesh mesh=new Scene.Mesh(bytes,model.version);
                assertEquals(22*3,mesh.positions.length);assertEquals(40*3,mesh.indices.length);
                Scene.Clip clip=new Scene.Clip(catalog.bytes(motion));assertEquals(4,clip.duration,0.001);
                float[] v=new float[4];clip.tracks.get("").get(0).sample(.5f,v);assertEquals(45,v[1],.001);
                a.mesh=mesh;a.scene(clip,"");View root=a.findViewById(android.R.id.content);
                LabTest.frame(root,"prism");float[] start=a.viewer.xy.clone();a.viewer.setTime(0.5f);LabTest.frame(root,"prism-turn");
                assertFalse(Arrays.equals(start,a.viewer.xy));a.viewer.wire=true;LabTest.frame(root,"prism-wire");
                a.onBackPressed();assertNull(a.viewer);
                assertThrows(Exception.class,()->new Scene.Mesh(Arrays.copyOf(bytes,50),model.version));
            }
        }
    }
}
