package ru.atlas.one.net;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import ru.atlas.one.OnePalette;

/** Last sixty one-second buckets. Unknown direction stays a distinct series. */
final class TrafficGraph extends View {
    final OnePalette c;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path line=new Path(),area=new Path();
    private final float dp;
    private long[][] data=new long[3][60];
    final int down,up;
    TrafficGraph(Context ctx,OnePalette colors){
        super(ctx);c=colors;dp=getResources().getDisplayMetrics().density;
        down=c.light?0xff007767:0xff54e4be;up=c.light?0xff664ab4:0xffb4a3ff;
    }
    void set(long[][] values){data=values;invalidate();}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        float w=getWidth(),h=getHeight()-21*dp,top=17*dp;
        long max=1;for(long[] series:data)for(long v:series)max=Math.max(max,v);
        paint.setStyle(Paint.Style.STROKE);paint.setColor(c.edge);paint.setStrokeWidth(dp);
        for(int i=0;i<=3;i++){
            float y=top+(h-top)*i/3;canvas.drawLine(0,y,w,y,paint);
        }
        paint.setStyle(Paint.Style.FILL);paint.setColor(c.muted);paint.setTextSize(11*dp);
        String right="0 с";
        canvas.drawText("−60 с",0,getHeight()-3*dp,paint);
        canvas.drawText(right,w-paint.measureText(right),getHeight()-3*dp,paint);
        canvas.drawText(Analyzer.size(max)+"/с",0,11*dp,paint);
        for(int k=0;k<3;k++){
            int color=k==0?c.muted:k==1?down:up;
            boolean any=false;line.reset();
            for(int i=0;i<60;i++){
                float x=w*i/59f,y=h-(h-top)*(data[k][i]/(float)max);
                if(data[k][i]>0)any=true;
                if(i==0)line.moveTo(x,y);else line.lineTo(x,y);
            }
            if(!any)continue;
            area.set(line);area.lineTo(w,h);area.lineTo(0,h);area.close();
            paint.setShader(new LinearGradient(0,top,0,h,(color&0xffffff)|0x48000000,color&0xffffff,Shader.TileMode.CLAMP));
            paint.setStyle(Paint.Style.FILL);canvas.drawPath(area,paint);paint.setShader(null);
            paint.setColor(color);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp*2);
            paint.setStrokeJoin(Paint.Join.ROUND);canvas.drawPath(line,paint);
        }
    }
}
