package ru.unity;

import android.os.*;
import android.view.View;
import android.widget.ListView;
import java.io.*;
import java.nio.file.Files;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;

/** Checks launcher and file indexing across API levels. Does not substitute for exercising JNI on a device. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,27,28,29,30,31,32,33,34,35,36})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class ViewerApiTest {
    @Test public void opensAndIndexesArchive()throws Exception{
        try(org.robolectric.android.controller.ActivityController<TextureActivity> owner=Robolectric.buildActivity(TextureActivity.class).setup()){
            TextureActivity a=owner.get();
            File file=new File(a.getCacheDir(),"test-input.zip");
            try(InputStream in=getClass().getResourceAsStream("/Atlas-UnityCache.zip")){
                Files.copy(in,file.toPath());
            }
            View root=a.findViewById(android.R.id.content);
            ListView rows=findList(root);
            assertNotNull(rows);assertEquals(0,rows.getCount());
            a.load(file,null,false);
            for(int i=0;i<200&&rows.getCount()==0;i++){
                Thread.sleep(15);Shadows.shadowOf(Looper.getMainLooper()).idle();
            }
            assertEquals(28,rows.getCount());
            assertFalse(a.isFinishing());
            System.out.println("API "+Build.VERSION.SDK_INT+" indexed 28 textures");
        }
    }
    static ListView findList(View view){
        if(view instanceof ListView)return (ListView)view;
        if(view instanceof android.view.ViewGroup){
            android.view.ViewGroup g=(android.view.ViewGroup)view;
            for(int i=0;i<g.getChildCount();i++){
                ListView found=findList(g.getChildAt(i));
                if(found!=null)return found;
            }
        }
        return null;
    }
}
