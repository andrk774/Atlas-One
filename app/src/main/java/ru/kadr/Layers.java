package ru.kadr;
import android.graphics.*;
import android.view.*;
class Layers {
    final Capture c;final WindowManager wm;
    TextureView preview;
    FrontPreview camera;
    View ink;
    Layers(Capture c){this.c=c;wm=c.getSystemService(WindowManager.class);}
    WindowManager.LayoutParams params(int size){
        WindowManager.LayoutParams p=new WindowManager.LayoutParams(size,size,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,PixelFormat.TRANSLUCENT);
        p.gravity=Gravity.TOP|Gravity.END;return p;
    }
    void align(WindowManager.LayoutParams p){
        android.util.DisplayMetrics m=c.getResources().getDisplayMetrics();
        p.width=p.height=Math.min(Math.min(m.widthPixels,m.heightPixels),(int)(144*m.density));
        int orientation=c.getResources().getConfiguration().orientation;
        int corner=c.getSharedPreferences("capture",0).getInt("camera"+orientation,0);
        p.gravity=(corner>=2?Gravity.BOTTOM:Gravity.TOP)|((corner&1)==1?Gravity.START:Gravity.END);
    }
    void rotate(){
        if(preview==null||!preview.isAttachedToWindow())return;
        WindowManager.LayoutParams p=(WindowManager.LayoutParams)preview.getLayoutParams();
        align(p);wm.updateViewLayout(preview,p);
    }
    void front(){
        preview=new TextureView(c);
        preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            public void onSurfaceTextureAvailable(SurfaceTexture tex,int w,int h){
                closeCamera();
                if(preview==null)return;
                camera=new FrontPreview(c,preview,tex);
                camera.start();
            }
            public boolean onSurfaceTextureDestroyed(SurfaceTexture t){closeCamera();return true;}
            public void onSurfaceTextureUpdated(SurfaceTexture t){}
            public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){if(camera!=null)camera.resize();}
        });
        WindowManager.LayoutParams p=params((int)(144*c.getResources().getDisplayMetrics().density));p.flags|=WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        align(p);wm.addView(preview,p);
    }
    void removePreview(){
        TextureView old=preview;preview=null;closeCamera();
        if(old==null)return;
        old.setSurfaceTextureListener(null);
        if(old.isAttachedToWindow()||old.getParent()!=null)try{wm.removeView(old);}catch(IllegalArgumentException ignored){}
    }
    void closeCamera(){if(camera!=null){camera.close();camera=null;}}
    void draw(){
        if(ink!=null){wm.removeView(ink);ink=null;return;}
        ink=new View(c){
            final Paint pen=new Paint(1);final Path path=new Path(); float x,y;boolean pressed;
            public boolean onTouchEvent(MotionEvent e){
                x=e.getX()/Math.max(1,getWidth());y=e.getY()/Math.max(1,getHeight());pressed=e.getAction()<1||e.getAction()==2;
                if(e.getAction()==0)path.moveTo(x,y);else path.lineTo(x,y);invalidate();return true;
            }
            protected void onDraw(Canvas canvas){
                pen.setColor(0xffff8057);pen.setStrokeWidth(7);pen.setStyle(Paint.Style.STROKE);
                Matrix scale=new Matrix();scale.setScale(getWidth(),getHeight());
                Path screen=new Path();path.transform(scale,screen);canvas.drawPath(screen,pen);
                if(pressed)canvas.drawCircle(x*getWidth(),y*getHeight(),36,pen);
            }
        };
        wm.addView(ink,params(-1));c.toast("Отключить рисование можно в уведомлении");
    }
    void close(){
        closeCamera();
        TextureView old=preview;
        View drawing=ink;
        preview=null;ink=null;
        if(old!=null)old.setSurfaceTextureListener(null);
        for(View view:new View[]{old,drawing}){
            if(view!=null&&(view.isAttachedToWindow()||view.getParent()!=null)){
                try{wm.removeView(view);}catch(IllegalArgumentException alreadyDetached){}
            }
        }
    }
}
