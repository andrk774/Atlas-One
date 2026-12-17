package ru.volna;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.os.*;
import android.view.*;
import java.util.function.IntConsumer;

/** HSV wheel and low-rate pixel preview. */
final class LightDial extends View {
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private float x,y,r;
    private final float[] hsv=new float[3],pixel=new float[3];
    private final IntConsumer pick;
    private Shader gradient;
    private boolean tracking;
    private LightScene value=LightScene.initial();
    private boolean on=true;
    private long beat=-10000;
    LightDial(Context c,IntConsumer pick){
        super(c);this.pick=pick;dp=getResources().getDisplayMetrics().density;
        setClickable(true);setFocusable(true);setContentDescription("Цветовой круг. Стрелки меняют оттенок и насыщенность");
    }
    void update(LightScene s,boolean power){
        value=s;on=power;Color.colorToHSV(s.rgb,hsv);invalidate();
    }
    void pulse(){beat=SystemClock.elapsedRealtime();invalidate();}
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){
        x=w*.5f;y=(h-44*dp)*.5f;r=Math.max(1,Math.min(x,y)-11*dp);
        int[] colors={0xffff0000,0xffffff00,0xff00ff00,0xff00ffff,0xff0000ff,0xffff00ff,0xffff0000};
        gradient=new ComposeShader(new SweepGradient(x,y,colors,null),
            new RadialGradient(x,y,r,Color.WHITE,0x00ffffff,Shader.TileMode.CLAMP),PorterDuff.Mode.SRC_OVER);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        float dx=e.getX()-x,dy=e.getY()-y;
        double dist=Math.hypot(dx,dy);
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                if(dist>r+10*dp)return false;
                tracking=true;getParent().requestDisallowInterceptTouchEvent(true);break;
            case MotionEvent.ACTION_UP:tracking=false;getParent().requestDisallowInterceptTouchEvent(false);performClick();break;
            case MotionEvent.ACTION_CANCEL:tracking=false;getParent().requestDisallowInterceptTouchEvent(false);return true;
            default:if(!tracking)return false;
        }
        hsv[0]=((float)Math.toDegrees(Math.atan2(dy,dx))+360)%360;hsv[1]=(float)Math.min(1,dist/r);hsv[2]=1;
        pick.accept(Color.HSVToColor(hsv));return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    @Override public boolean onKeyDown(int key,KeyEvent e){
        switch(key){
            case KeyEvent.KEYCODE_DPAD_LEFT:hsv[0]=(hsv[0]+345)%360;break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:hsv[0]=(hsv[0]+15)%360;break;
            case KeyEvent.KEYCODE_MINUS:hsv[1]=Math.max(0,hsv[1]-.1f);break;
            case KeyEvent.KEYCODE_PLUS:hsv[1]=Math.min(1,hsv[1]+.1f);break;
            default:return super.onKeyDown(key,e);
        }
        hsv[2]=1;pick.accept(Color.HSVToColor(hsv));return true;
    }
    @Override protected void onDraw(Canvas c){
        pen.setShader(null);pen.setColor(0xff0d1220);
        c.drawCircle(x,y,r+6*dp,pen);pen.setShader(gradient);c.drawCircle(x,y,r,pen);pen.setShader(null);
        float px=x+r*hsv[1]*(float)Math.cos(Math.toRadians(hsv[0])),py=y+r*hsv[1]*(float)Math.sin(Math.toRadians(hsv[0]));
        pen.setColor(0x99000000);c.drawCircle(px,py,11*dp,pen);
        pen.setColor(0xffffffff);c.drawCircle(px,py,9*dp,pen);
        pen.setColor(value.rgb);c.drawCircle(px,py,6*dp,pen);
        long now=SystemClock.elapsedRealtime();float tick=(now%120000L)/1000f*(.2f+value.speed*.018f);
        float pulse=Math.max(0,1-(now-beat)/430f);
        float cy=getHeight()-21*dp;
        pen.setColor(0xff101622);
        c.drawRoundRect(4*dp,cy-15*dp,getWidth()-4*dp,cy+15*dp,15*dp,15*dp,pen);
        int count=Math.max(6,(int)((getWidth()/dp-24)/14));
        for(int i=0;i<count;i++){
            float t=(i+.5f)/count,cx=12*dp+t*(getWidth()-24*dp),amount=1;
            int rgb=value.rgb;
            switch(value.fx){
                case 1:amount=(float)(.57+.43*Math.sin(tick*3));break;
                case 2:pixel[0]=(360*t+tick*100)%360;pixel[1]=.85f;pixel[2]=1;rgb=Color.HSVToColor(pixel);break;
                case 3:amount=(float)Math.max(.1,1-Math.abs(t-.5-.49*Math.sin(tick*3))*6);break;
                case 4:amount=(float)(.76+.13*Math.cos(tick*18+i)+.1*Math.sin(tick*27+i*2));break;
            }
            float intensity=on?Math.min(1,amount*value.level/100f+pulse*.5f):0;
            pen.setColor(rgb);pen.setAlpha((int)(35*intensity));c.drawCircle(cx,cy,8*dp,pen);
            pen.setColor(on?rgb:0xff273040);pen.setAlpha(on?(int)(30+225*intensity):255);
            c.drawCircle(cx,cy,(3.8f+pulse*1.6f)*dp,pen);
        }
        if(on&&(value.fx!=0||pulse>0)&&isShown()&&getWindowVisibility()==VISIBLE&&ValueAnimator.areAnimatorsEnabled())
            postInvalidateDelayed(55);
    }
}
