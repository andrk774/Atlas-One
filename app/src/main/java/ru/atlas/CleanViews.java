package ru.atlas;

import android.animation.*;
import android.app.*;
import android.content.res.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import static android.view.ViewGroup.LayoutParams.*;

abstract class CleanViews extends ru.tools.BackActivity {
    static final int BG=0xff0e1724,CARD=0xff1a2737,INK=0xfff1f7ff,MUTED=0xffabbed1,
        MINT=0xff62ebd4,RED=0xffffb2a4,DEEP=0xff0b262c,LINE=0xff314355;
    static final int[] colors={MINT,0xff88baff,0xffc5aaff,0xffffb98d,0xff93dfa1,0xff88cffa,0xffffdd83,0xffeda4c2,0xffaabaff};
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    LinearLayout box(boolean row){
        LinearLayout v=new LinearLayout(this);v.setOrientation(row?0:1);v.setGravity(row?Gravity.CENTER_VERTICAL:Gravity.START);return v;
    }
    void gap(LinearLayout p,int n){p.addView(new Space(this),dp(n),dp(n));}
    void stretch(LinearLayout p,View v){p.addView(v,new LinearLayout.LayoutParams(0,-2,1));}
    void grow(LinearLayout p,View v){p.addView(v,new LinearLayout.LayoutParams(-1,0,1));}
    GradientDrawable bg(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    void action(View v,int color,int radius,Runnable run){
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x45a2e0f6),bg(color,radius),null));
        v.setFocusable(true);v.setOnClickListener(x->run.run());
    }
    TextView txt(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        t.setGravity(Gravity.CENTER_VERTICAL);return t;
    }
    void max(TextView t,int lines){
        t.setMaxLines(lines);t.setEllipsize(TextUtils.TruncateAt.END);
    }
    TextView button(String s,boolean primary,Runnable run){
        TextView t=txt(s,16,primary?DEEP:INK,true);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(52));
        t.setPadding(dp(10),dp(9),dp(10),dp(9));action(t,primary?MINT:CARD,16,run);return t;
    }
    LinearLayout card(){
        LinearLayout c=box(false);c.setBackground(bg(CARD,20));c.setPadding(dp(16),dp(15),dp(16),dp(15));return c;
    }
    void caption(LinearLayout page,String title){
        gap(page,20);TextView h=txt(title,18,INK,true);h.setPadding(dp(2),0,0,0);page.addView(h);gap(page,10);
    }
    void hint(LinearLayout page,String title){
        TextView note=txt(title,13,MUTED,false);note.setPadding(dp(3),dp(7),dp(3),dp(3));page.addView(note);
    }
    LinearLayout tile(int icon,String title,String desc,String value,Runnable run){
        LinearLayout row=box(true);row.setPadding(dp(12),dp(11),dp(10),dp(11));row.setMinimumHeight(dp(68));
        row.addView(new Mark(icon),dp(40),dp(40));gap(row,12);
        LinearLayout content=box(false);content.addView(txt(title,16,INK,true));
        if(desc!=null&&!desc.isEmpty()){TextView note=txt(desc,13,MUTED,false);max(note,3);content.addView(note);}
        stretch(row,content);
        if(value!=null){
            gap(row,5);TextView amount=txt(value,14,MINT,true);amount.setMaxWidth(dp(92));row.addView(amount);
        }
        if(run!=null){gap(row,6);TextView arrow=txt("›",23,MUTED,false);row.addView(arrow);action(row,CARD,16,run);}
        else row.setBackground(bg(CARD,16));
        return row;
    }
    final class Mark extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final int type,tint;
        Mark(int type){
            super(CleanViews.this);this.type=type;tint=colors[type%colors.length];
            setBackground(bg((tint&0xffffff)|0x23000000,13));
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.85f);paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);paint.setColor(tint);
        }
        void line(Canvas c,float x,float y,float a,float b){c.drawLine(x,y,a,b,paint);}
        void rect(Canvas c,int x,int y,int w,int h){c.drawRoundRect(x,y,w,h,2.6f,2.6f,paint);}
        @Override protected void onDraw(Canvas c){
            c.scale(getWidth()/40f,getHeight()/40f);
            switch(type){
                case 0:
                    c.drawOval(10,10,30,17,paint);line(c,10,14,10,26);line(c,30,14,30,26);
                    c.drawArc(10,16,30,23,0,180,false,paint);c.drawArc(10,22,30,29,0,180,false,paint);break;
                case 1:rect(c,12,9,28,31);line(c,16,16,24,16);line(c,16,21,24,21);line(c,16,26,20,26);break;
                case 2:rect(c,15,15,30,30);line(c,10,24,10,10);line(c,10,10,24,10);break;
                case 3:rect(c,9,11,31,29);c.drawCircle(24,16,2,paint);line(c,10,26,17,19);line(c,17,19,26,28);break;
                case 4:rect(c,10,11,30,29);line(c,10,17,30,17);line(c,17,22,23,22);break;
                case 5:line(c,20,9,20,24);line(c,14,18,20,24);line(c,26,18,20,24);line(c,10,29,30,29);break;
                case 6:rect(c,9,12,31,28);line(c,13,24,21,24);line(c,26,24,27,24);break;
                case 7:case 10:c.drawCircle(20,20,10,paint);line(c,20,14,20,20);line(c,20,20,25,23);break;
                case 8:for(int i=0;i<2;i++)for(int j=0;j<2;j++)rect(c,10+12*i,10+12*j,18+12*i,18+12*j);break;
                case 9:line(c,10,16,10,28);line(c,10,28,30,28);line(c,30,28,30,14);line(c,30,14,20,14);
                    line(c,20,14,17,11);line(c,17,11,10,11);line(c,10,11,10,16);break;
                case 11:c.drawCircle(20,20,10,paint);line(c,13,27,27,13);break;
                default:
                    Path path=new Path();path.moveTo(18,9);path.quadTo(19,19,29,20);path.quadTo(19,21,18,31);
                    path.quadTo(17,21,7,20);path.quadTo(17,19,18,9);c.drawPath(path,paint);
                    line(c,27,9,27,15);line(c,24,12,30,12);
            }
        }
    }
    final class Ring extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF bounds=new RectF();
        final long[] sizes;
        final long total;
        final String top,lower;
        ValueAnimator animation;
        float fraction=1;
        Ring(long[] sizes,long total,String top,String lower){
            super(CleanViews.this);
            this.sizes=sizes;this.total=total;this.top=top;this.lower=lower;
            setContentDescription(top+" "+lower);
        }
        @Override protected void onAttachedToWindow(){
            super.onAttachedToWindow();
            PowerManager power=getSystemService(PowerManager.class);
            if(ValueAnimator.areAnimatorsEnabled()&&power!=null&&!power.isPowerSaveMode()&&
               !ru.tools.Hub.prefs(CleanViews.this).getBoolean("eco",false)){
                animation=ValueAnimator.ofFloat(0,1);animation.setDuration(520);
                animation.addUpdateListener(v->{fraction=(Float)v.getAnimatedValue();invalidate();});animation.start();
            }
        }
        @Override protected void onDetachedFromWindow(){
            if(animation!=null)animation.cancel();fraction=1;super.onDetachedFromWindow();
        }
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();float radius=Math.min(w,h)*.44f;
            bounds.set(w/2f-radius,h/2f-radius,w/2f+radius,h/2f+radius);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(radius*.172f);
            paint.setStrokeCap(Paint.Cap.BUTT);paint.setColor(0xff34495c);c.drawOval(bounds,paint);
            float angle=-90;
            for(int i=0;i<sizes.length&&total>0;i++){
                float arc=360f*((float)sizes[i]/total)*fraction;
                paint.setColor(colors[i]);if(arc>0)c.drawArc(bounds,angle,Math.max(arc*.8f,arc-(sizes.length>1?3:0)),false,paint);
                angle+=arc;
            }
            paint.setStyle(Paint.Style.FILL);paint.setTextAlign(Paint.Align.CENTER);
            paint.setTypeface(Typeface.DEFAULT_BOLD);paint.setColor(INK);paint.setTextSize(radius*.45f);
            if(paint.measureText(top)>radius*1.44f)paint.setTextSize(paint.getTextSize()*radius*1.44f/paint.measureText(top));
            c.drawText(top,w/2f,h/2f+radius*.04f,paint);
            paint.setTypeface(Typeface.DEFAULT);paint.setTextSize(radius*.235f);paint.setColor(MUTED);
            c.drawText(lower,w/2f,h/2f+radius*.39f,paint);
        }
    }
}
