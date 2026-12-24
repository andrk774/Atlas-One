package ru.volna;

import android.graphics.*;
import android.widget.SeekBar;

/** Vertical drawing and hit testing with the standard Android accessibility range and keyboard. */
final class Fader extends SeekBar {
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final int rail,accent;
    final float d;
    float start;
    boolean moving,held;
    Fader(Screen host,int initial,int rail,int accent,String name,java.util.function.IntConsumer action){
        super(host);this.rail=rail;this.accent=accent;d=getResources().getDisplayMetrics().density;
        setMax(86);setProgress(initial+80);setFocusable(true);setContentDescription("Уровень • "+name+" • дБ");
        setOnSeekBarChangeListener(new ProMixer.Listener(){
            public void onProgressChanged(SeekBar s,int n,boolean user){action.accept(n-80);}
        });
        setOnLongClickListener(v->{held=true;setProgress(80);return true;});
        setPadding(0,0,0,0);
    }
    final Runnable hold=()->{if(!moving&&isPressed())performLongClick();};
    @Override public boolean onTouchEvent(android.view.MotionEvent e){
        int a=e.getActionMasked();
        if(a==0){
            getParent().requestDisallowInterceptTouchEvent(true);
            setPressed(true);start=e.getY();moving=held=false;postDelayed(hold,500);
        }
        if(a==2&&Math.abs(e.getY()-start)>3*d)moving=true;
        if(!held&&(moving||a==1)&&a!=3){
            float val=(getHeight()-14*d-e.getY())/Math.max(1,getHeight()-28*d);
            setProgress(Math.round(86*val));
        }
        if(a==1||a==3){
            removeCallbacks(hold);setPressed(false);getParent().requestDisallowInterceptTouchEvent(false);
            if(!held&&a==1)performClick();
        }
        return true;
    }
    @Override public boolean onKeyDown(int code,android.view.KeyEvent e){
        if(code==19||code==20){setProgress(getProgress()+(code==19?1:-1));return true;}
        return super.onKeyDown(code,e);
    }
    @Override protected void onDraw(Canvas c){
        float x=getWidth()*.5f,h=getHeight()-28*d,y=14*d+h*(1-getProgress()/86f);
        p.setColor(rail);p.setStrokeWidth(d*1.4f);
        for(int i=0;i<=16;i++){
            float gap=d*(i%4==0?28:20),yy=14*d+h*i/16;
            c.drawLine(x-gap,yy,x+gap,yy,p);
        }
        p.setColor(rail);c.drawRoundRect(x-4*d,11*d,x+4*d,getHeight()-11*d,4*d,4*d,p);
        p.setColor(accent);c.drawRoundRect(x-2*d,y,x+2*d,getHeight()-11*d,2*d,2*d,p);
        p.setColor(isFocused()?0xffffba6a:accent);
        c.drawRoundRect(x-21*d,y-10*d,x+21*d,y+10*d,5*d,5*d,p);
        p.setColor(0xff142435);c.drawLine(x-14*d,y,x+14*d,y,p);
    }
}
