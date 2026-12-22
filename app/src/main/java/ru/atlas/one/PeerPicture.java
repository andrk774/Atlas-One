package ru.atlas.one;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.widget.ImageView;

/** A viewer-only annotation in normalized image coordinates. It never leaves this view. */
final class PeerPicture extends ImageView {
    private final Paint ring=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds=new RectF();
    private boolean allowed;
    private float x=-1,y=-1;
    PeerPicture(Context context){
        super(context);
        ring.setStyle(Paint.Style.STROKE);ring.setStrokeWidth(5);
    }
    void pointer(boolean enabled){
        allowed=enabled;
        if(!enabled){x=-1;y=-1;invalidate();}
    }
    private boolean content(){
        if(getDrawable()==null)return false;
        bounds.set(getDrawable().getBounds());
        getImageMatrix().mapRect(bounds);
        bounds.offset(getPaddingLeft(),getPaddingTop());
        return !bounds.isEmpty();
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        if(!allowed||!content())return super.onTouchEvent(event);
        if(event.getActionMasked()==MotionEvent.ACTION_UP&&bounds.contains(event.getX(),event.getY())){
            x=(event.getX()-bounds.left)/bounds.width();y=(event.getY()-bounds.top)/bounds.height();
            invalidate();performClick();
        }
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        if(!allowed||x<0||!content())return;
        float px=bounds.left+x*bounds.width(),py=bounds.top+y*bounds.height();
        float radius=14*getResources().getDisplayMetrics().density;
        ring.setColor(Color.WHITE);canvas.drawCircle(px,py,radius+4,ring);
        ring.setColor(Color.RED);canvas.drawCircle(px,py,radius,ring);
    }
}
