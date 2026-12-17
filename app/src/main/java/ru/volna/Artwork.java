package ru.volna;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.animation.LinearInterpolator;

final class Artwork extends View {
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    final ValueAnimator motion=ValueAnimator.ofFloat(0,1);
    Bitmap cover;
    float phase;long last;
    int oldTint,oldW,oldH;Shader halo;
    final Shader vinyl=new SweepGradient(0,0,new int[]{0xff131523,0xff384d66,0xff10121e,0xff3a4260,0xff131523},null);
    final Path clip=new Path();final Rect src=new Rect();final RectF dst=new RectF();
    volatile float[] bins;
    int tint=0xff226477;
    Artwork(Context context){
        super(context);
        motion.setDuration(3200);
        motion.setRepeatCount(ValueAnimator.INFINITE);
        motion.setInterpolator(new LinearInterpolator());
        motion.addUpdateListener(a->{long now=android.os.SystemClock.uptimeMillis();if(now-last>=32){last=now;phase=(float)a.getAnimatedValue();invalidate();}});
    }
    void active(boolean playing){
        if(((Screen)getContext()).flag("eco"))playing=false;
        if(playing&&!motion.isStarted())motion.start();
        else if(playing&&motion.isPaused())motion.resume();
        else if(!playing&&motion.isRunning())motion.pause();
    }
    protected void onDetachedFromWindow(){motion.cancel();super.onDetachedFromWindow();}
    protected void onDraw(Canvas c){
        if(getWidth()<2||getHeight()<2)return;
        float x=getWidth()/2f,y=getHeight()/2f;
        float r=Math.min(x*.68f,y*.56f);
        float pulse=(float)Math.sin(phase*2*Math.PI);
        c.drawColor(0xff090e1c);
        if(halo==null||oldW!=getWidth()||oldH!=getHeight()||oldTint!=tint){
            oldW=getWidth();oldH=getHeight();oldTint=tint;
            halo=new RadialGradient(x,y,r*2,new int[]{tint,0xff252349,0xff090e1c},null,Shader.TileMode.CLAMP);
            clip.reset();clip.addCircle(0,0,r,Path.Direction.CW);dst.set(-r,-r,r,r);
        }
        paint.setAlpha(255);paint.setShader(halo);
        c.drawRect(0,0,2*x,2*y,paint);paint.setShader(null);
        c.translate(x,y);
        paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(r*.014f);
        float[] levels=bins;
        for(int i=0;i<96;i++){
            float end=levels!=null?r*(1.07f+.42f*levels[i]):r*(1.12f+.15f*(float)Math.pow(Math.sin(i*.31+phase*Math.PI*2),2)+.04f*pulse);

            paint.setColor(i%4==0?((Screen)getContext()).MINT:0x998395fb);
            c.drawLine(0,r*1.05f,0,end,paint);c.rotate(3.75f);
        }
        if(cover!=null){
            c.clipPath(clip);
            paint.setFilterBitmap(true);paint.setAlpha(255);
            int w=cover.getWidth(),h=cover.getHeight(),d=Math.min(w,h);
            src.set((w-d)/2,(h-d)/2,(w+d)/2,(h+d)/2);c.drawBitmap(cover,src,dst,paint);
        }else{
            c.rotate(360*phase);paint.setShader(vinyl);
            c.drawCircle(0,0,r,paint);paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1);paint.setColor(0x44839fbf);
            for(int i=42;i<98;i+=4)c.drawCircle(0,0,r*i/100,paint);
            paint.setStyle(Paint.Style.FILL);paint.setColor(((Screen)getContext()).MINT);c.drawCircle(0,0,r*.37f,paint);
            paint.setColor(((Screen)getContext()).BG);c.drawCircle(0,0,r*.085f,paint);
        }
    }
}
