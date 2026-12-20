package ru.volna;

import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.function.IntConsumer;

/** A single vertical fader with a 0 dB centre line and accessible step controls. */
final class EqBand extends View {
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Screen s;
    private final int rail,accent;
    private final IntConsumer change;
    int value;
    EqBand(Screen s,int rail,int accent,int initial,String hz,IntConsumer change){
        super(s);this.s=s;this.rail=rail;this.accent=accent;this.change=change;
        setFocusable(true);setClickable(true);
        setContentDescription(hz.replace("к"," тысяч")+" Гц");value=initial;
    }
    void update(int db){value=db;invalidate();}
    private void commit(int db){
        db=AudioTuning.limit(db,-20,20);
        if(value==db)return;
        update(db);change.accept(db);
    }
    @Override protected void onDraw(Canvas c){
        float x=getWidth()*.5f,y=getHeight()*.5f,top=s.dp(10),h=y-top;
        float knob=y-value*h/20f;
        pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeWidth(s.dp(5));pen.setColor(rail);
        c.drawLine(x,top,x,getHeight()-top,pen);
        pen.setColor(accent);c.drawLine(x,y,x,knob,pen);
        pen.setStrokeWidth(s.dp(1));c.drawLine(x-s.dp(6),y,x+s.dp(6),y,pen);
        if(isFocused()||isPressed()){pen.setAlpha(70);c.drawCircle(x,knob,s.dp(11),pen);pen.setAlpha(255);}
        pen.setColor(accent);c.drawCircle(x,knob,s.dp(7),pen);
        pen.setColor(s.CARD);c.drawCircle(x,knob,s.dp(3),pen);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        int a=e.getActionMasked();
        if(a==MotionEvent.ACTION_DOWN){setPressed(true);getParent().requestDisallowInterceptTouchEvent(true);}
        if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){
            getParent().requestDisallowInterceptTouchEvent(false);setPressed(false);invalidate();
            if(a==MotionEvent.ACTION_UP)performClick();
            return true;
        }
        if(a==MotionEvent.ACTION_DOWN||a==MotionEvent.ACTION_MOVE)
            commit(Math.round(20*(getHeight()/2f-e.getY())/Math.max(1,getHeight()/2f-s.dp(10))));
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    @Override public boolean onKeyDown(int key,KeyEvent e){
        if(key==KeyEvent.KEYCODE_DPAD_UP&&value<20){commit(value+1);return true;}
        if(key==KeyEvent.KEYCODE_DPAD_DOWN&&value>-20){commit(value-1);return true;}
        return super.onKeyDown(key,e);
    }
    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info){
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName("android.widget.SeekBar");
        info.setRangeInfo(range(value));
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_FORWARD);
        info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_BACKWARD);
    }
    @Override public boolean performAccessibilityAction(int action,Bundle args){
        if(action==AccessibilityNodeInfo.AccessibilityAction.ACTION_SET_PROGRESS.getId()&&args!=null)
            commit(Math.round(args.getFloat(AccessibilityNodeInfo.ACTION_ARGUMENT_PROGRESS_VALUE)));
        else if(action==AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)commit(value+1);
        else if(action==AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)commit(value-1);
        else return super.performAccessibilityAction(action,args);
        return true;
    }

    @SuppressWarnings("deprecation") // Constructor is public from API 30.
    private static AccessibilityNodeInfo.RangeInfo range(int value){
        int type=AccessibilityNodeInfo.RangeInfo.RANGE_TYPE_INT;
        return android.os.Build.VERSION.SDK_INT>=30 ? new AccessibilityNodeInfo.RangeInfo(type,-20,20,value)
            : AccessibilityNodeInfo.RangeInfo.obtain(type,-20,20,value);
    }
}
