package ru.fraza.translate;

import android.content.Context;
import android.graphics.*;
import android.text.*;
import android.view.*;
import java.util.*;

/** Rectangles stay in original bitmap pixels, independent of orientation and view size. */
final class PhotoCanvas46 extends View {
    private final Bitmap image;
    final Rect selected;
    private final RectF display=new RectF(),target=new RectF();
    private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final ArrayList<Label> labels=new ArrayList<>();
    private final int accent;
    private final float density;
    private final Runnable changed;
    boolean show;
    private boolean mark;
    private int anchorX,anchorY;
    private boolean dragging;
    private final Rect previous=new Rect();

    private static final class Label {
        final Rect bounds;final String text;
        StaticLayout layout;
        int w,h;
        Label(Rect r,String s){bounds=new Rect(r);text=s;}
        void draw(Canvas c,RectF dest){
            int width=(int)dest.width(),height=(int)dest.height();
            if(width<2||height<2)return;
            if(layout==null||width!=w||height!=h){
                w=width;h=height;TextPaint paint=new TextPaint(Paint.ANTI_ALIAS_FLAG);
                paint.setColor(0xff142c3b);paint.setTypeface(Typeface.DEFAULT_BOLD);
                int max=Math.min(74,h),best=1,min=1;
                while(max>=min){
                    int mid=(max+min)/2;paint.setTextSize(mid);
                    StaticLayout candidate=make(paint);
                    if(candidate.getHeight()<=h){best=mid;min=mid+1;}else max=mid-1;
                }
                paint.setTextSize(best);layout=make(paint);
            }
            int save=c.save();c.clipRect(dest);c.drawColor(0xf6f9fcff);
            c.translate(dest.left,dest.top+Math.max(0,(height-layout.getHeight())/2f));layout.draw(c);c.restoreToCount(save);
        }
        StaticLayout make(TextPaint paint){
            return StaticLayout.Builder.obtain(text,0,text.length(),paint,w).setIncludePad(false)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER).setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE).build();
        }
    }
    PhotoCanvas46(Context context,Bitmap image,int accent,Runnable selectedChanged){
        super(context);this.image=image;this.accent=accent;changed=selectedChanged;
        density=getResources().getDisplayMetrics().density;
        selected=new Rect(0,0,image.getWidth(),image.getHeight());
        setContentDescription("Изображение. Выделите текст по диагонали или нажмите «Весь кадр».");
        setFocusable(true);
    }
    void original(){show=false;mark=false;invalidate();}
    void entire(){mark=false;selected.set(0,0,image.getWidth(),image.getHeight());show=false;invalidate();changed.run();}
    void put(String s){
        labels.removeIf(l->l.bounds.equals(selected));
        if(labels.size()>=24)labels.remove(0);
        labels.add(new Label(selected,s));show=true;invalidate();
    }
    boolean translated(){return !labels.isEmpty();}
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        float scale=Math.min((float)w/image.getWidth(),(float)h/image.getHeight());
        float dx=(w-scale*image.getWidth())/2f,dy=(h-scale*image.getHeight())/2f;
        display.set(dx,dy,w-dx,h-dy);
    }
    private void map(Rect r){
        float x=display.width()/image.getWidth(),y=display.height()/image.getHeight();
        target.set(display.left+x*r.left,display.top+y*r.top,display.left+x*r.right,display.top+y*r.bottom);
    }
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);brush.setStyle(Paint.Style.FILL);brush.setColor(Color.WHITE);
        canvas.drawBitmap(image,null,display,brush);
        if(show)for(Label l:labels){map(l.bounds);l.draw(canvas,target);}
        if(!show&&(dragging||mark)){
            map(selected);
            brush.setColor(0x77071019);
            int save=canvas.save();canvas.clipOutRect(target);canvas.drawRect(display,brush);canvas.restoreToCount(save);
            brush.setColor(accent);brush.setStyle(Paint.Style.STROKE);brush.setStrokeWidth(2*density);canvas.drawRect(target,brush);
        }
    }
    static int pixel(float touch,float origin,float length,int bound){
        return Math.max(0,Math.min(bound,Math.round((touch-origin)*bound/Math.max(1,length))));
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!isEnabled())return false;
        int x=pixel(e.getX(),display.left,display.width(),image.getWidth());
        int y=pixel(e.getY(),display.top,display.height(),image.getHeight());
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                if(!display.contains(e.getX(),e.getY()))return false;
                previous.set(selected);dragging=true;anchorX=x;anchorY=y;
                if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            case MotionEvent.ACTION_MOVE:
            case MotionEvent.ACTION_UP:
                if(!dragging)return false;
                selected.set(Math.min(x,anchorX),Math.min(y,anchorY),Math.max(x,anchorX),Math.max(y,anchorY));
                if(e.getActionMasked()==MotionEvent.ACTION_UP){
                    dragging=false;if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);
                    if(selected.width()<8||selected.height()<8){selected.set(previous);performClick();}
                    else{show=false;mark=true;changed.run();}
                }
                invalidate();return true;
            case MotionEvent.ACTION_CANCEL:
                selected.set(previous);dragging=false;invalidate();return true;
            default:return true;
        }
    }
    @Override public boolean performClick(){super.performClick();return true;}
}
