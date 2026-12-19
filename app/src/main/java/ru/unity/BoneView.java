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
    final List<Bone> bones=new ArrayList<>();
    final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
    final float[] value=new float[4],local=new float[16];
    long start=SystemClock.uptimeMillis();
    final boolean animate=android.animation.ValueAnimator.areAnimatorsEnabled();
    BoneView(Context c,Scene.Clip clip){
        super(c);this.clip=clip;
        Map<String,Bone> drawn=new HashMap<>();
        for(String key:new TreeSet<>(clip.tracks.keySet())){
            Bone b=new Bone(key,drawn,clip.tracks.get(key));drawn.put(key,b);bones.add(b);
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
    @Override protected void onDraw(Canvas canvas){
        float time=animate&&clip.duration>0?(SystemClock.uptimeMillis()-start)/1000f%clip.duration:0;
        float left=Float.MAX_VALUE,top=left,right=-left,bottom=-left;
        for(Bone b:bones){
            pose(b,time);
            left=Math.min(left,x(b));top=Math.min(top,y(b));right=Math.max(right,x(b));bottom=Math.max(bottom,y(b));
        }
        float scale=.83f*Math.min(getWidth()/Math.max(.001f,right-left),getHeight()/Math.max(.001f,bottom-top));
        if(!Float.isFinite(scale)||scale<=0)return;
        canvas.translate(getWidth()/2f,getHeight()/2f);canvas.scale(scale,scale);canvas.translate(-(left+right)/2,-(top+bottom)/2);
        brush.setStrokeWidth(3/scale);brush.setColor(0xff80c5ff);
        for(Bone b:bones)if(b.parent!=null)canvas.drawLine(x(b.parent),y(b.parent),x(b),y(b),brush);
        brush.setColor(0xff87e8ca);
        for(Bone b:bones)canvas.drawCircle(x(b),y(b),5/scale,brush);
        if(animate&&clip.duration>0&&isShown())postInvalidateDelayed(40);
    }
}
