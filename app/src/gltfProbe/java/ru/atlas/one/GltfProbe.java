package ru.atlas.one;
import android.app.Activity;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.ByteBuffer;
import com.google.android.filament.Engine;
import com.google.android.filament.android.UiHelper;
import com.google.android.filament.utils.*;

public final class GltfProbe extends Activity implements Choreographer.FrameCallback {
    private ModelViewer viewer;
    private boolean active;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        try(InputStream stream=getAssets().open("gem.glb")){
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            byte[] block=new byte[4096];int n;
            while((n=stream.read(block))>0)bytes.write(block,0,n);
            ByteBuffer model=ByteBuffer.allocateDirect(bytes.size());model.put(bytes.toByteArray());model.flip();
            Utils.INSTANCE.init();
            SurfaceView surface=new SurfaceView(this);
            LinearLayout screen=new LinearLayout(this);screen.setOrientation(LinearLayout.VERTICAL);
            CheckBox low=new CheckBox(this);low.setText("Экономичный режим • без постобработки");screen.addView(low);
            screen.addView(surface,new LinearLayout.LayoutParams(-1,0,1));setContentView(screen);
            viewer=new ModelViewer(surface,Engine.create(),new UiHelper(),null);
            surface.setOnTouchListener(viewer);
            viewer.loadModelGlb(model);
            if(viewer.getAsset()==null)throw new IOException();
            viewer.transformToUnitCube(new Float3(0f,0f,-4f));
            low.setOnCheckedChangeListener((v,checked)->viewer.getView().setPostProcessingEnabled(!checked));
        }catch(IOException|RuntimeException|LinkageError bad){
            Toast.makeText(this,"Не удалось открыть тестовую сцену",Toast.LENGTH_LONG).show();finish();
        }
    }
    @Override protected void onResume(){super.onResume();if(viewer!=null&&!isFinishing()){active=true;Choreographer.getInstance().postFrameCallback(this);}}
    @Override protected void onPause(){active=false;Choreographer.getInstance().removeFrameCallback(this);super.onPause();}
    @Override public void doFrame(long t){
        if(!active)return;
        viewer.render(t);Choreographer.getInstance().postFrameCallback(this);
    }
    // ModelViewer registers a detach listener on its SurfaceView for destruction.
}
