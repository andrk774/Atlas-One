package ru.atlas.one;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import ru.tools.Fields;

/** Editable trigger, condition and two destinations with native, keyboard-focusable nodes. */
final class RuleGraph extends LinearLayout {
    private static final int YES=0xff08745d,NO=0xff995017;
    private final OnePalette palette;
    private final Paint wire=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextView trigger,condition,yes,no;
    private final LinearLayout branches;

    RuleGraph(Context c,Runnable onTrigger,Runnable onCondition,Runnable onYes,Runnable onNo){
        super(c);palette=new OnePalette(c);
        setOrientation(VERTICAL);setWillNotDraw(false);
        wire.setStrokeWidth(dp(2));wire.setStyle(Paint.Style.STROKE);
        wire.setStrokeCap(Paint.Cap.ROUND);wire.setStrokeJoin(Paint.Join.ROUND);
        trigger=node(this,"Когда",Fields.BLUE,onTrigger);
        condition=node(this,"Если",0xff694ab1,onCondition);
        branches=new LinearLayout(c);branches.setBaselineAligned(false);
        LayoutParams lp=new LayoutParams(-1,-2);lp.topMargin=dp(32);addView(branches,lp);
        yes=node(branches,"Тогда",YES,onYes);
        no=node(branches,"Иначе",NO,onNo);
    }
    private int dp(int px){return Math.round(px*getResources().getDisplayMetrics().density);}
    private TextView node(LinearLayout parent,String title,int color,Runnable action){
        Context c=getContext();LinearLayout box=Fields.section(c);box.setTag("rule."+title);Design.managed(box);
        int tint=Design.readable(color,palette.card);
        box.setMinimumHeight(dp(68));box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(dp(13),dp(10),dp(13),dp(12));
        TextView label=new TextView(c);label.setText(title+"   ▾");label.setTextColor(tint);
        label.setTextSize(14);label.setTypeface(Typeface.DEFAULT_BOLD);
        TextView value=new TextView(c);value.setTextColor(palette.ink);value.setTextSize(16);
        value.setPadding(0,dp(3),0,0);box.addView(label);box.addView(value);
        box.setFocusable(true);box.setOnClickListener(v->action.run());
        GradientDrawable border=(GradientDrawable)box.getBackground();
        border.setStroke(dp(1),tint);border.setColor(palette.card);
        box.setOnFocusChangeListener((v,f)->{
            border.setStroke(dp(f?3:1),tint);border.setColor(f?Design.mix(palette.card,tint,.12f):palette.card);
        });
        LayoutParams lp=parent==this?new LayoutParams(-1,-2):new LayoutParams(0,-1,1);
        if(parent==this)lp.topMargin=dp(parent.getChildCount()==0?10:24);
        else if(parent.getChildCount()>0)lp.leftMargin=dp(12);
        parent.addView(box,lp);return value;
    }
    void set(String when,String test,String then,String otherwise){
        trigger.setText(when);condition.setText(test);yes.setText(then);
        no.setText(otherwise);((View)no.getParent()).setVisibility(otherwise==null?GONE:VISIBLE);
        invalidate();
    }
    private void arrow(Canvas c,float x,float y){
        c.drawLine(x-dp(4),y-dp(5),x,y,wire);c.drawLine(x+dp(4),y-dp(5),x,y,wire);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        View top=(View)trigger.getParent(),test=(View)condition.getParent();
        float mid=getWidth()/2f,end=test.getTop()-dp(3);
        wire.setColor(palette.accent);c.drawLine(mid,top.getBottom(),mid,end,wire);arrow(c,mid,end);
        float start=test.getBottom(),joint=start+dp(12);end=branches.getTop()-dp(3);
        wire.setColor(palette.light?0xff694ab1:0xffc2abff);c.drawLine(mid,start,mid,joint,wire);
        for(int i=0;i<branches.getChildCount();i++){
            View branch=branches.getChildAt(i);if(branch.getVisibility()==GONE)continue;
            float x=(branch.getLeft()+branch.getRight())/2f;
            wire.setColor(palette.light?(i==0?YES:NO):(i==0?0xff74e6cb:0xffffc796));
            c.drawLine(mid,joint,x,joint,wire);c.drawLine(x,joint,x,end,wire);arrow(c,x,end);
        }
    }
}
