package ru.unity;

import android.content.Context;
import android.graphics.*;
import android.view.*;

/** Checkerboard, fit, pinch zoom and pan. Double tap restores the original scale. */
final class Preview extends View {
    Bitmap image;
    private final RectF frame=new RectF();
    interface Sampler {void sample(int x,int y);}
    Sampler sampler;
    static Bitmap plane(Exporter.Picture source,int shift)throws java.io.IOException{
        int width=source.bitmap.getWidth(),height=source.bitmap.getHeight();
        Bitmap dst=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
        int[] row=new int[width];
        for(int y=0;y<height;y++){
            UnityFile.check();
            for(int x=0;x<width;x++){
                // Sample raw RGBA, including RGB of fully transparent pixels.
                int color=source.pixels[y*width+x];
                row[x]=0xff000000|((color>>>shift)&255)*0x10101;
            }
            dst.setPixels(row,0,width,0,y,width,1);
        }
        return dst;
    }
    final Paint checks=new Paint(),art=new Paint(Paint.FILTER_BITMAP_FLAG);
    final ScaleGestureDetector pinch;
    final GestureDetector taps;
    float zoom=1,x,y,previousX,previousY;
    Preview(Context context,Bitmap image){
        super(context);this.image=image;
        int side=Math.max(4,Math.round(10*getResources().getDisplayMetrics().density));
        Bitmap tile=Bitmap.createBitmap(2*side,2*side,Bitmap.Config.ARGB_8888);
        Canvas grid=new Canvas(tile);grid.drawColor(0xff363f50);checks.setColor(0xff252d3d);
        grid.drawRect(0,0,side,side,checks);grid.drawRect(side,side,side*2,side*2,checks);
        checks.setShader(new BitmapShader(tile,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT));
        pinch=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            public boolean onScale(ScaleGestureDetector s){
                float old=zoom;zoom=Math.min(12f,Math.max(1f,zoom*s.getScaleFactor()));
                x+=(s.getFocusX()-getWidth()/2f-x)*(1-zoom/old);
                y+=(s.getFocusY()-getHeight()/2f-y)*(1-zoom/old);invalidate();return true;
            }
        });
        taps=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener(){
            public boolean onDown(MotionEvent e){return true;}
            public boolean onSingleTapConfirmed(MotionEvent e){
                if(sampler==null||!frame.contains(e.getX(),e.getY()))return false;
                int u=(int)((e.getX()-frame.left)*image.getWidth()/frame.width());
                int v=(int)((e.getY()-frame.top)*image.getHeight()/frame.height());
                sampler.sample(Math.min(u,image.getWidth()-1),Math.min(v,image.getHeight()-1));return true;
            }
            public boolean onDoubleTap(MotionEvent e){zoom=zoom>1?1:3;x=y=0;invalidate();return true;}
        });
    }
    @Override protected void onDraw(Canvas c){
        if(image.isRecycled())return;
        float w=getWidth(),h=getHeight();
        float scale=zoom*Math.min(w/image.getWidth(),h/image.getHeight());
        float rw=image.getWidth()*scale,rh=image.getHeight()*scale;
        float dx=Math.max(0,(rw-w)/2),dy=Math.max(0,(rh-h)/2);
        x=Math.max(-dx,Math.min(x,dx));y=Math.max(-dy,Math.min(y,dy));
        frame.set((w-rw)/2+x,(h-rh)/2+y,(w+rw)/2+x,(h+rh)/2+y);
        c.drawRect(frame,checks);art.setFilterBitmap(scale<2);c.drawBitmap(image,null,frame,art);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        pinch.onTouchEvent(e);taps.onTouchEvent(e);
        if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&zoom>1&&e.getPointerCount()==1){
            x+=e.getX()-previousX;y+=e.getY()-previousY;invalidate();
        }
        previousX=e.getX();previousY=e.getY();return true;
    }
}
