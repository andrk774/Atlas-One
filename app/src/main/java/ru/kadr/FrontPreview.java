package ru.kadr;

import android.content.Context;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.*;
import android.hardware.camera2.params.*;
import android.os.*;
import android.util.Size;
import android.view.*;
import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A single front-facing preview. Only the main looper owns the texture, device and session. */
final class FrontPreview {
    private final Handler ui=new Handler(Looper.getMainLooper());
    private final ExecutorService opener=Executors.newSingleThreadExecutor();
    private final TextureView view;
    private final Capture owner;
    private final SurfaceTexture texture;
    private volatile boolean closed;
    private CameraDevice device;
    private CameraCaptureSession session;
    private Surface surface;
    private Size size;
    private int orientation;

    FrontPreview(Capture owner,TextureView view,SurfaceTexture texture){
        this.owner=owner;this.view=view;this.texture=texture;
    }

    // Keep the stream small. Do not request a made-up size or the first 4K stream.
    static Size choose(Size[] supported,int side){
        if(supported==null)return null;
        Size best=null;
        long score=Long.MAX_VALUE;
        int target=Math.min(480,Math.max(240,side));
        for(Size candidate:supported){
            if(candidate==null)continue;
            int lo=Math.min(candidate.getWidth(),candidate.getHeight());
            int hi=Math.max(candidate.getWidth(),candidate.getHeight());
            if(lo<=0)continue;
            long cost=(lo<target?1000000L:0L)+4L*Math.abs(lo-target)+hi;
            if(cost<score){score=cost;best=candidate;}
        }
        return best;
    }
    private final Runnable openTimeout=()->failed("Камера не ответила вовремя");
    void start(){
        if(closed)return;
        ui.postDelayed(openTimeout,12000);
        CameraManager manager=owner.getSystemService(CameraManager.class);
        int side=Math.max(view.getWidth(),view.getHeight());
        opener.execute(()->{
            try{
                for(String id:manager.getCameraIdList()){
                    if(closed)return;
                    CameraCharacteristics info=manager.getCameraCharacteristics(id);
                    if(!Integer.valueOf(CameraCharacteristics.LENS_FACING_FRONT).equals(
                            info.get(CameraCharacteristics.LENS_FACING)))continue;
                    StreamConfigurationMap streams=info.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                    if(streams==null)continue;
                    Size selected=choose(streams.getOutputSizes(SurfaceTexture.class),side);
                    if(selected==null)continue;
                    Integer degrees=info.get(CameraCharacteristics.SENSOR_ORIENTATION);
                    ui.post(()->prepare(selected,degrees==null?0:degrees));
                    if(!closed){
                        if(Build.VERSION.SDK_INT>=28)manager.openCamera(id,ui::post,callback);
                        else manager.openCamera(id,callback,ui);
                    }
                    return;
                }
            }catch(SecurityException denied){
                ui.post(()->failed("Нет разрешения на камеру"));return;
            }catch(CameraAccessException|RuntimeException unavailable){/* report on UI thread */}
            ui.post(this::failed);
        });
    }
    private void prepare(Size selected,int rotation){
        if(closed)return;
        try{
            size=selected;orientation=rotation;
            texture.setDefaultBufferSize(size.getWidth(),size.getHeight());
            surface=new Surface(texture);
            resize();
        }catch(RuntimeException unavailable){failed();}
    }
    void resize(){
        if(closed||size==null||view.getDisplay()==null)return;
        int degrees=view.getDisplay().getRotation()*90;
        boolean swap=(orientation+degrees)%180!=0;
        float w=swap?size.getHeight():size.getWidth();
        float h=swap?size.getWidth():size.getHeight();
        float vw=view.getWidth(),vh=view.getHeight();
        if(vw<=0||vh<=0)return;
        float scale=Math.max(vw/w,vh/h);
        Matrix matrix=new Matrix();
        matrix.setRotate(-degrees,vw/2,vh/2);
        matrix.postScale(scale*w/vw,scale*h/vh,vw/2,vh/2);
        view.setTransform(matrix);
    }
    // Android 8.x has no SessionConfiguration or executor overload.
    @SuppressWarnings("deprecation")
    private void configureOreo(CameraDevice camera)throws CameraAccessException{
        camera.createCaptureSession(Collections.singletonList(surface),configured,ui);
    }
    private final CameraDevice.StateCallback callback=new CameraDevice.StateCallback(){
        @Override public void onOpened(CameraDevice cam){
            if(closed){cam.close();return;}
            device=cam;
            if(surface==null||!surface.isValid()){failed();return;}
            try{
                if(Build.VERSION.SDK_INT>=28){
                    cam.createCaptureSession(new SessionConfiguration(SessionConfiguration.SESSION_REGULAR,
                            Collections.singletonList(new OutputConfiguration(surface)),ui::post,configured));
                }else configureOreo(cam);
            }catch(CameraAccessException|RuntimeException unavailable){failed();}
        }
        @Override public void onDisconnected(CameraDevice cam){if(cam!=device)cam.close();failed("Связь с камерой потеряна");}
        @Override public void onError(CameraDevice cam,int error){if(cam!=device)cam.close();failed(reason(error));}
    };
    private final CameraCaptureSession.StateCallback configured=new CameraCaptureSession.StateCallback(){
        @Override public void onConfigured(CameraCaptureSession next){
            if(closed){next.close();return;}
            session=next;
            try{
                CaptureRequest.Builder builder=device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                builder.addTarget(surface);
                next.setRepeatingRequest(builder.build(),null,ui);ui.removeCallbacks(openTimeout);
            }catch(CameraAccessException|RuntimeException unavailable){failed();}
        }
        @Override public void onConfigureFailed(CameraCaptureSession next){next.close();failed();}
    };
    static String reason(int error){
        if(error==CameraDevice.StateCallback.ERROR_CAMERA_IN_USE||error==CameraDevice.StateCallback.ERROR_MAX_CAMERAS_IN_USE)
            return "Камера занята";
        if(error==CameraDevice.StateCallback.ERROR_CAMERA_DISABLED)return "Доступ к камере отключён";
        return "Фронтальная камера недоступна";
    }
    private void failed(){failed("Фронтальная камера недоступна");}
    private void failed(String message){
        if(closed)return;
        close();
        view.setVisibility(View.GONE);
        if(owner.layers!=null&&owner.layers.camera==this)owner.layers.removePreview();
        owner.toast(message+" · окно камеры закрыто");
    }
    void close(){
        if(closed)return;
        closed=true;ui.removeCallbacks(openTimeout);
        opener.shutdown();
        if(session!=null)try{session.close();}catch(RuntimeException ignored){}
        if(device!=null)try{device.close();}catch(RuntimeException ignored){}
        if(surface!=null)surface.release();
        surface=null;device=null;session=null;
    }
}
