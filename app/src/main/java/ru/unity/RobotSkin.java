package ru.unity;
import android.graphics.*;

/** Two-bone linear blend skinning in bind-local coordinates on the demo arm. */
final class RobotSkin {
    static final int RINGS=25, SIDES=8;
    final float[] vertices=new float[RINGS*SIDES*3];
    final float[] bind=new float[vertices.length];
    final float[] weights=new float[RINGS];
    private Path face;
    RobotSkin(){
        for(int r=0;r<RINGS;r++){
            float x=2f*r/(RINGS-1);
            float t=Math.min(1,Math.max(0,(x-.78f)/.44f));
            weights[r]=t*t*(3-2*t);
            float radius=.085f+.04f*(float)Math.abs(Math.sin(Math.PI*x));
            for(int i=0;i<SIDES;i++){
                int j=3*(r*SIDES+i);
                bind[j]=x;bind[j+1]=radius*(float)Math.cos(i*Math.PI/4);bind[j+2]=radius*(float)Math.sin(i*Math.PI/4);
            }
        }
    }
    void update(float[] shoulder,float[] elbow){
        for(int i=0;i<bind.length;i+=3){
            float w=weights[i/3/SIDES],x=bind[i],y=bind[i+1],z=bind[i+2];
            for(int k=0;k<3;k++){
                float a=x*shoulder[k]+y*shoulder[4+k]+z*shoulder[8+k]+shoulder[12+k];
                float b=(x-1)*elbow[k]+y*elbow[4+k]+z*elbow[8+k]+elbow[12+k];
                vertices[i+k]=a+(b-a)*w;
            }
        }
    }
    void point(int r,int s,boolean first){
        int i=3*(r*SIDES+s);float x=vertices[i]+.32f*vertices[i+2],y=-vertices[i+1]+.17f*vertices[i+2];
        if(first)face.moveTo(x,y);else face.lineTo(x,y);
    }
    void draw(Canvas c,Paint p){
        if(face==null)face=new Path();
        for(int pass=0;pass<2;pass++)for(int i=0;i<SIDES;i++){
            if((i<4)!=(pass==1))continue;
            for(int j=0;j<RINGS-1;j++){
                int next=(i+1)%SIDES;
                face.rewind();point(j,i,true);point(j,next,false);point(j+1,next,false);point(j+1,i,false);face.close();
                p.setColor(j==11||j==12?0xffffb562:Color.rgb(24,80+i*16,130+i*13));c.drawPath(face,p);
            }
        }
    }
}
