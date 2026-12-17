package ru.kadr;
import android.graphics.*;
import android.view.*;
import android.hardware.Camera;
class Layers {
    final Capture c;final WindowManager wm;
    TextureView preview;
    Camera camera;
    View ink;
    Layers(Capture c){this.c=c;wm=c.getSystemService(WindowManager.class);}
    WindowManager.LayoutParams params(int size){
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(size,size,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.END;return p;
    }
    void front(){
        preview=new TextureView(c);
        preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            public void onSurfaceTextureAvailable(SurfaceTexture tex,int w,int h){
                try{
                    Camera.CameraInfo info=new Camera.CameraInfo();
                    for(int i=0;i<Camera.getNumberOfCameras();i++){
                        Camera.getCameraInfo(i,info);
                        if(info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT){
                            camera=Camera.open(i);camera.setDisplayOrientation((360-info.orientation-wm.getDefaultDisplay().getRotation()*90+720)%360);
                            camera.setPreviewTexture(tex);camera.startPreview();return;
                        }
                    }
                    throw new Exception();
                }catch(Exception e){closeCamera();c.toast("Камера недоступна");}
            }
            public boolean onSurfaceTextureDestroyed(SurfaceTexture t){closeCamera();return true;}
            public void onSurfaceTextureUpdated(SurfaceTexture t){}
            public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){}
        });
        WindowManager.LayoutParams p=params((int)(144*c.getResources().getDisplayMetrics().density));p.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        wm.addView(preview,p);
    }
    void closeCamera(){if(camera!=null){camera.release();camera=null;}}
    void draw(){
        if(ink!=null){wm.removeView(ink);ink=null;return;}
        ink=new View(c){
            final Paint pen=new Paint(1);final Path path=new Path(); float x,y;boolean pressed;
            public boolean onTouchEvent(MotionEvent e){
                x=e.getX();y=e.getY();pressed=e.getAction()<1||e.getAction()==2;
                if(e.getAction()==0)path.moveTo(x,y);else path.lineTo(x,y);invalidate();return true;
            }
            protected void onDraw(Canvas canvas){
                pen.setColor(0xffff8057);pen.setStrokeWidth(7);pen.setStyle(Paint.Style.STROKE);canvas.drawPath(path,pen);
                if(pressed)canvas.drawCircle(x,y,36,pen);
            }
        };
        wm.addView(ink,params(-1));c.toast("Отключить рисование можно в уведомлении");
    }
    void close(){closeCamera();if(preview!=null&&preview.isAttachedToWindow())wm.removeView(preview);if(ink!=null&&ink.isAttachedToWindow())wm.removeView(ink);}
}
