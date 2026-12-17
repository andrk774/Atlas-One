package ru.atlas.one;

import android.app.*;
import android.graphics.ImageFormat;
import android.hardware.Camera;
import android.os.*;
import android.view.*;
import android.widget.*;
import com.google.zxing.PlanarYUVLuminanceSource;
import com.google.zxing.ReaderException;
import java.io.IOException;
import java.util.List;
import java.util.function.Consumer;

/** A single preview frame at a time. The active screen validates the decoded payload. */
@SuppressWarnings("deprecation")
final class WifiScanner implements SurfaceHolder.Callback {
    private final Activity host;
    private final AlertDialog dialog;
    private final Consumer<String> accept;
    private final HandlerThread thread=new HandlerThread("wifi-qr");
    private final Handler io;
    private volatile boolean closed;
    private Camera camera;
    private final SurfaceView preview;
    WifiScanner(Activity activity,Consumer<WifiCode> result){
        this(activity,"Сканирование Wi-Fi",text->{
            try{result.accept(WifiCode.parse(text));}
            catch(IllegalArgumentException ex){Toast.makeText(activity,ex.getMessage(),Toast.LENGTH_LONG).show();}
        });
    }
    WifiScanner(Activity activity,String title,Consumer<String> result){
        host=activity;accept=result;
        preview=new SurfaceView(activity);
        FrameLayout frame=new FrameLayout(activity);
        int height=Math.min(activity.getResources().getDisplayMetrics().heightPixels/2,
            (int)(340*activity.getResources().getDisplayMetrics().density));
        frame.addView(preview,new FrameLayout.LayoutParams(-1,height,Gravity.CENTER));
        dialog=new ru.tools.FieldDialog(activity).setTitle(title)
            .setMessage("Поместите QR-код целиком в кадр. Изображение останется на устройстве.")
            .setView(frame).setNegativeButton("Отмена",null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        thread.start();io=new Handler(thread.getLooper());
        preview.getHolder().addCallback(this);
        dialog.setOnDismissListener(d->stop());
    }
    void show(){dialog.show();}
    void close(){stop();dialog.dismiss();}
    private void stop(){
        if(closed)return;
        closed=true;
        io.removeCallbacksAndMessages(null);
        io.post(()->{
            try{release();}finally{thread.quitSafely();}
        });
    }
    private void release(){
        Camera c=camera;camera=null;
        if(c==null)return;
        try{c.setOneShotPreviewCallback(null);c.stopPreview();}catch(RuntimeException ignored){}
        try{c.release();}catch(RuntimeException ignored){}
    }
    private void finish(String result,String message){
        host.runOnUiThread(()->{
            if(closed||host.isFinishing()||host.isDestroyed())return;
            close();
            if(result!=null)accept.accept(result);
            else Toast.makeText(host,message,Toast.LENGTH_LONG).show();
        });
    }
    private void unavailable(){finish(null,"Камера недоступна. Выберите изображение с QR-кодом.");}
    public void surfaceCreated(SurfaceHolder holder){
        int rotation=host.getWindowManager().getDefaultDisplay().getRotation()*90;
        io.post(()->{
            if(closed||camera!=null)return;
            try{
                int id=0;
                Camera.CameraInfo info=new Camera.CameraInfo();
                for(int i=0;i<Camera.getNumberOfCameras();i++){
                    Camera.getCameraInfo(i,info);
                    if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK){id=i;break;}
                }
                Camera.getCameraInfo(id,info);
                camera=Camera.open(id);
                if(closed)return;
                Camera.Parameters p=camera.getParameters();
                List<String> modes=p.getSupportedFocusModes();
                if(modes!=null&&modes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))
                    p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
                Camera.Size best=null;
                for(Camera.Size size:p.getSupportedPreviewSizes()){
                    if(best==null||Math.abs(size.width-960)<Math.abs(best.width-960))best=size;
                }
                if(best!=null)p.setPreviewSize(best.width,best.height);
                p.setPreviewFormat(ImageFormat.NV21);
                camera.setParameters(p);
                int angle=info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT?
                    (360-(info.orientation+rotation)%360)%360:(info.orientation-rotation+360)%360;
                camera.setDisplayOrientation(angle);
                Camera.Size size=camera.getParameters().getPreviewSize();
                preview.post(()->{
                    if(closed)return;
                    View frame=(View)preview.getParent();
                    if(frame==null||frame.getWidth()==0||frame.getHeight()==0)return;
                    float ratio=angle%180==0?(float)size.width/size.height:(float)size.height/size.width;
                    int w=Math.min(frame.getWidth(),Math.round(frame.getHeight()*ratio));
                    preview.setLayoutParams(new FrameLayout.LayoutParams(w,Math.round(w/ratio),Gravity.CENTER));
                });
                camera.setErrorCallback((err,c)->unavailable());
                camera.setPreviewDisplay(holder);camera.startPreview();
                requestFrame();
            }catch(IOException|RuntimeException failure){unavailable();}
        });
    }
    private void requestFrame(){
        if(closed||camera==null)return;
        try{camera.setOneShotPreviewCallback((data,c)->{
            if(closed||c!=camera)return;
            try{
                Camera.Size s=c.getParameters().getPreviewSize();
                if(data!=null){
                    String code=new com.google.zxing.qrcode.QRCodeReader().decode(new com.google.zxing.BinaryBitmap(
                        new com.google.zxing.common.HybridBinarizer(new PlanarYUVLuminanceSource(data,s.width,s.height,0,0,s.width,s.height,false)))).getText();
                    finish(code,null);return;
                }
            }catch(ReaderException miss){/* Wait for a readable frame. */}
            catch(IllegalArgumentException unsupported){finish(null,unsupported.getMessage());return;}
            catch(RuntimeException|OutOfMemoryError failure){unavailable();return;}
            if(!closed)io.postDelayed(this::requestFrame,150);
        });}catch(RuntimeException failure){unavailable();}
    }
    public void surfaceChanged(SurfaceHolder h,int f,int w,int height){}
    public void surfaceDestroyed(SurfaceHolder h){if(!closed)close();}
}
