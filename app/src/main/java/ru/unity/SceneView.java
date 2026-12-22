package ru.unity;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.opengl.Matrix;
import java.util.*;
import android.os.SystemClock;
import android.widget.SeekBar;

/** Interactive orthographic preview. Draw back to front and keep the vertex buffers across frames. */
final class SceneView extends View {
    final Scene.Mesh mesh;
    final float[] xy,model=new float[16],q=new float[4],rot=new float[16],product=new float[16];
    final long[] order;
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Path path=new Path();
    final ScaleGestureDetector scale;
    float yaw=-23,pitch=16,zoom=1,px,py,time;
    boolean wire,playing;
    int channel=-1;
    static boolean outside(float x,float y){return x<0||y<0||x>1||y>1;}
    void drawUV(Canvas c,float[] uv){
        float side=.78f*Math.min(getWidth(),getHeight())*zoom;
        float x=(getWidth()-side)/2,y=(getHeight()-side)/2;
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1);paint.setColor(0xff506781);
        for(int i=0;i<=10;i++){
            float a=i*side/10;
            c.drawLine(x+a,y,x+a,y+side,paint);c.drawLine(x,y+a,x+side,y+a,paint);
        }
        paint.setStrokeWidth(2);paint.setColor(0xfff2f4f7);c.drawRect(x,y,x+side,y+side,paint);
        int[] idx=mesh.indices;
        for(int i=0;i<idx.length;i+=3){
            boolean warn=false;path.rewind();
            for(int j=0;j<3;j++){
                float u=uv[2*idx[i+j]],v=uv[2*idx[i+j]+1];
                warn|=outside(u,v);
                if(j==0)path.moveTo(x+u*side,y+(1-v)*side);else path.lineTo(x+u*side,y+(1-v)*side);
            }
            path.close();paint.setColor(warn?0xffff996e:0xff7cead1);c.drawPath(path,paint);
        }
    }
    long last;
    List<Scene.Curve> curves=Collections.emptyList();
    float duration;
    SeekBar seek;
    SceneView(Context context,Scene.Mesh data){
        super(context);mesh=data;xy=new float[mesh.positions.length];order=new long[mesh.indices.length/3];
        setContentDescription(data.name+" • 3D");setBackgroundColor(0xff111a29);
        scale=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d){
                zoom=Math.min(8,Math.max(.15f,zoom*d.getScaleFactor()));invalidate();return true;
            }
        });
    }
    void setTime(float seconds){time=seconds;last=SystemClock.uptimeMillis();invalidate();}
    void reset(){yaw=-23;pitch=16;zoom=1;invalidate();}
    @Override public boolean onTouchEvent(MotionEvent e){
        scale.onTouchEvent(e);
        if(e.getActionMasked()==MotionEvent.ACTION_MOVE&&e.getPointerCount()==1){
            yaw+=(e.getX()-px)*180/Math.max(1,getWidth());pitch+=(e.getY()-py)*180/Math.max(1,getHeight());invalidate();
        }
        px=e.getX();py=e.getY();return true;
    }
    private void quaternion(){
        float x=q[0],y=q[1],z=q[2],w=q[3];
        Matrix.setIdentityM(rot,0);
        rot[0]=1-2*(y*y+z*z);rot[1]=2*(x*y+w*z);rot[2]=2*(x*z-w*y);
        rot[4]=2*(x*y-w*z);rot[5]=1-2*(x*x+z*z);rot[6]=2*(y*z+w*x);
        rot[8]=2*(x*z+w*y);rot[9]=2*(y*z-w*x);rot[10]=1-2*(x*x+y*y);
        Matrix.multiplyMM(product,0,model,0,rot,0);System.arraycopy(product,0,model,0,16);
    }
    @Override protected void onDraw(Canvas c){
        if(channel>=0&&mesh.uv.containsKey(channel)){drawUV(c,mesh.uv.get(channel));return;}
        if(playing&&duration>0){
            long now=SystemClock.uptimeMillis();time=(time+(now-last)/1000f)%duration;last=now;
            if(seek!=null)seek.setProgress((int)(time*1000/duration));
            postInvalidateDelayed(32);
        }
        int w=getWidth(),h=getHeight();float mag=Math.min(w,h)*.39f*zoom/mesh.radius;
        float[] m=model;
        Matrix.setRotateM(m,0,pitch,1,0,0);Matrix.rotateM(m,0,yaw,0,1,0);
        for(int mode:new int[]{2,0,1,3})for(Scene.Curve f:curves)if(f.kind==mode){
            f.sample(time,q);
            switch(mode){
                case 2: Matrix.translateM(m,0,q[0],q[1],q[2]);break;
                case 0: quaternion();break;
                case 1: Matrix.rotateM(m,0,q[1],0,1,0);Matrix.rotateM(m,0,q[0],1,0,0);Matrix.rotateM(m,0,q[2],0,0,1);break;
                case 3: Matrix.scaleM(m,0,q[0],q[1],q[2]);break;
            }
        }
        float[] v=mesh.positions,orig=mesh.center;
        for(int i=0;i<v.length;i+=3){
            float x=v[i]-orig[0],y=v[i+1]-orig[1],z=v[i+2]-orig[2];
            xy[i]=w*.5f+mag*(x*m[0]+y*m[4]+z*m[8]+m[12]);
            xy[i+1]=h*.5f-mag*(x*m[1]+y*m[5]+z*m[9]+m[13]);
            xy[i+2]=mag*(x*m[2]+y*m[6]+z*m[10]+m[14]);
        }
        int[] idx=mesh.indices;
        for(int i=0;i<order.length;i++){
            int p=i*3;float z=xy[idx[p]*3+2]+xy[idx[p+1]*3+2]+xy[idx[p+2]*3+2];
            int bits=Float.floatToIntBits(z);order[i]=((long)(bits^(bits>>31&0x7fffffff))<<32)|p;
        }
        Arrays.sort(order);
        for(long face:order){
            int p=(int)face,a=3*idx[p],b=3*idx[p+1],d=3*idx[p+2];
            float u=xy[b]-xy[a],v1=xy[b+1]-xy[a+1],s=xy[b+2]-xy[a+2];
            float r=xy[d]-xy[a],t=xy[d+1]-xy[a+1],l=xy[d+2]-xy[a+2];
            float nx=v1*l-s*t,ny=s*r-u*l,nz=u*t-v1*r;
            float dot=(float)Math.abs((-.38*nx-.67*ny+.63*nz)/Math.sqrt(.000001+nx*nx+ny*ny+nz*nz));
            path.rewind();path.moveTo(xy[a],xy[a+1]);path.lineTo(xy[b],xy[b+1]);path.lineTo(xy[d],xy[d+1]);path.close();
            if(!wire){
                paint.setStyle(Paint.Style.FILL);paint.setColor(Color.rgb(28+(int)(120*dot),73+(int)(173*dot),116+(int)(115*dot)));
                c.drawPath(path,paint);
            }
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(wire?1.6f:1);paint.setColor(wire?0xff80ead6:0x5042c3c9);c.drawPath(path,paint);
        }
        paint.setStyle(Paint.Style.FILL);paint.setStrokeWidth(3);paint.setTextSize(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,13,getResources().getDisplayMetrics()));
        float length=Math.min(getWidth(),getHeight())*.07f,anchor=length*1.7f;
        for(int n=0;n<3;n++){
            paint.setColor(n==0?0xffff8e8e:n==1?0xff71e0bc:0xff80baff);
            float dx=m[4*n],dy=-m[4*n+1],scale=length/Math.max(1,(float)Math.hypot(dx,dy));
            c.drawLine(anchor,anchor,anchor+dx*scale,anchor+dy*scale,paint);
            c.drawText("XYZ".substring(n,n+1),anchor+dx*scale,anchor+dy*scale,paint);
        }
    }
}
