package ru.unity;

import android.content.Context;
import android.graphics.*;
import android.opengl.Matrix;
import android.os.SystemClock;
import android.view.View;
import java.util.*;

/** Reconstruct only the hierarchy explicitly represented by transform paths in a clip. */
final class BoneView extends View {
    static final class Bone {
        final String path;
        final List<Scene.Curve> curves;
        final float[] world=new float[16];
        final Bone parent;
        Bone(String key,Map<String,Bone> drawn,List<Scene.Curve> tracks){
            path=key;curves=tracks;
            int at=key.lastIndexOf('/');
            parent=drawn.get(at<0?"":key.substring(0,at));
        }
    }
    final Scene.Clip clip;
    final RobotSkin skin;
    final List<Bone> bones=new ArrayList<>();
    final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
    final float[] value=new float[4],local=new float[16];
    float time,speed=1;
    boolean playing,loop=true,labels;
    private float left=Float.MAX_VALUE,top=left,right=-left,bottom=-left;
    private long last;
    Runnable changed=()->{};
    void seek(float seconds){
        time=Math.max(0,Math.min(clip.duration,seconds));
        last=SystemClock.uptimeMillis();changed.run();invalidate();
    }
    void play(boolean enabled){
        playing=enabled&&clip.duration>0;
        seek(playing&&time>=clip.duration?0:time);
    }
    void advance(float seconds){
        if(!playing)return;
        time+=seconds*speed;
        if(time>=clip.duration){
            if(loop)time%=clip.duration;
            else{time=clip.duration;playing=false;}
        }
        changed.run();
    }
    @Override protected void onWindowVisibilityChanged(int visibility){
        super.onWindowVisibilityChanged(visibility);
        if(visibility!=VISIBLE&&playing)play(false);
    }
    @Override protected void onDetachedFromWindow(){playing=false;super.onDetachedFromWindow();}
    BoneView(Context c,Scene.Clip clip){
        super(c);this.clip=clip;skin=clip.example?new RobotSkin():null;
        Map<String,Bone> drawn=new HashMap<>();
        for(String key:new TreeSet<>(clip.tracks.keySet())){
            Bone b=new Bone(key,drawn,clip.tracks.get(key));drawn.put(key,b);bones.add(b);
        }
        // A stable camera keeps root translation visible, even with one joint.
        for(int frame=0;frame<=8;frame++)for(Bone b:bones){
            pose(b,clip.duration*frame/8f);
            bounds(b);
        }
        setBackgroundColor(0xff101f33);
        setContentDescription("Дорожки скелета • "+bones.size());
    }
    void pose(Bone b,float t){
        Matrix.setIdentityM(local,0);
        for(int order=0;order<4;order++){
            int mode=order==0?2:order==1?0:order==2?1:3;
            for(Scene.Curve c:b.curves)if(c.kind==mode){
                c.sample(t,value);
                float x=value[0],y=value[1],z=value[2];
                if(mode==2)Matrix.translateM(local,0,x,y,z);
                if(mode==0){
                    float length=(float)Math.sqrt(x*x+y*y+z*z);
                    if(length>.00001f)Matrix.rotateM(local,0,(float)Math.toDegrees(2*Math.atan2(length,value[3])),x/length,y/length,z/length);
                }
                if(mode==1){Matrix.rotateM(local,0,y,0,1,0);Matrix.rotateM(local,0,x,1,0,0);Matrix.rotateM(local,0,z,0,0,1);}
                if(mode==3)Matrix.scaleM(local,0,x,y,z);
            }
        }
        if(b.parent==null)System.arraycopy(local,0,b.world,0,16);
        else Matrix.multiplyMM(b.world,0,b.parent.world,0,local,0);
    }
    float x(Bone b){return b.world[12]+.32f*b.world[14];}
    float y(Bone b){return -b.world[13]+.17f*b.world[14];}
    private void bounds(Bone b){
        float x=x(b),y=y(b);
        if(!Float.isFinite(x)||!Float.isFinite(y))return;
        left=Math.min(left,x);top=Math.min(top,y);right=Math.max(right,x);bottom=Math.max(bottom,y);
    }
    private void axis(Canvas c,Bone b,int offset,int color,float length){
        float dx=b.world[offset]+.32f*b.world[offset+2],dy=-b.world[offset+1]+.17f*b.world[offset+2];
        double norm=Math.hypot(dx,dy);
        if(norm<.00001||!Double.isFinite(norm))return;
        brush.setColor(color);
        c.drawLine(x(b),y(b),x(b)+(float)(dx/norm)*length,y(b)+(float)(dy/norm)*length,brush);
    }
    @Override protected void onDraw(Canvas canvas){
        if(playing){
            long now=SystemClock.uptimeMillis();advance((now-last)/1000f);last=now;
            if(playing&&isShown())postInvalidateDelayed(33);
        }
        for(Bone b:bones){pose(b,time);bounds(b);}
        if(left>right)return;
        float scale=.73f*Math.min(getWidth()/Math.max(.001f,right-left),getHeight()/Math.max(.001f,bottom-top));
        if(!Float.isFinite(scale)||scale<=0)return;
        canvas.translate(getWidth()/2f,getHeight()/2f);canvas.scale(scale,scale);canvas.translate(-(left+right)/2,-(top+bottom)/2);
        float unit=getResources().getDisplayMetrics().density/scale;
        if(skin!=null){
            skin.update(bones.get(1).world,bones.get(2).world);
            skin.draw(canvas,brush);
        }
        brush.setStrokeCap(Paint.Cap.ROUND);brush.setStrokeWidth(4*unit);brush.setColor(0xff80c5ff);
        for(Bone b:bones)if(b.parent!=null)canvas.drawLine(x(b.parent),y(b.parent),x(b),y(b),brush);
        brush.setStrokeWidth(2*unit);brush.setTextSize(12*unit);
        int i=0;
        for(Bone b:bones){
            float length=(bones.size()==1?54:16)*unit;
            axis(canvas,b,0,0xffff987a,length);
            axis(canvas,b,4,0xff87e8ca,length);
            axis(canvas,b,8,0xffbd9aff,length);
            brush.setColor(b.parent==null?0xfff8cf72:0xfff4f7ff);
            canvas.drawCircle(x(b),y(b),4*unit,brush);
            if(labels&&++i<=32){
                String name=b.path.isEmpty()?"Корень":UnityFile.baseName(b.path);
                if(name.length()>18)name=name.substring(0,17)+"…";
                float at=x(b)>((left+right)*.5f)?x(b)-brush.measureText(name)-7*unit:x(b)+7*unit;
                canvas.drawText(name,at,y(b)-6*unit,brush);
            }
        }
    }
}
