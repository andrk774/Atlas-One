package ru.kadr;
import android.util.Size;
import android.view.TextureView;
import android.view.View;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,35})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class PreviewTest {
    @Test public void smallOverlayAvoidsHighResolutionStreams(){
        Size[] streams={new Size(3840,2160),new Size(320,240),new Size(640,480),new Size(1280,720)};
        assertEquals(streams[1],FrontPreview.choose(streams,144));
        assertEquals(streams[2],FrontPreview.choose(streams,360));
        assertNull(FrontPreview.choose(new Size[0],360));
        assertEquals(streams[1],FrontPreview.choose(new Size[]{streams[1]},480));
    }
    @Test public void closingTwiceDetachesEvenWhenOverlayWasNeverAdded(){
        Capture service=Robolectric.buildService(Capture.class).get();
        Layers l=new Layers(service);
        l.preview=new TextureView(service);
        l.ink=new View(service);
        l.close();
        l.close();
        assertNull(l.preview);
        assertNull(l.ink);
    }
    @Test public void cameraUnavailableHasSpecificReason(){
        assertEquals("Камера занята",FrontPreview.reason(android.hardware.camera2.CameraDevice.StateCallback.ERROR_CAMERA_IN_USE));
        assertEquals("Доступ к камере отключён",FrontPreview.reason(android.hardware.camera2.CameraDevice.StateCallback.ERROR_CAMERA_DISABLED));
    }
    @Test public void cameraFailureLeavesDrawingLayerAlone(){
        Capture service=Robolectric.buildService(Capture.class).get();
        Layers layers=new Layers(service);layers.preview=new TextureView(service);layers.ink=new View(service);
        layers.removePreview();layers.removePreview();assertNull(layers.preview);assertNotNull(layers.ink);layers.close();
    }
}
