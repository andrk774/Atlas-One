package ru.tools;
import android.app.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.os.*;
import java.util.concurrent.*;
import java.util.function.*;

public final class StudioUI {
    private static final ThreadPoolExecutor pool=new ThreadPoolExecutor(2,2,20,TimeUnit.SECONDS,new ArrayBlockingQueue<>(6));
    static {pool.allowCoreThreadTimeOut(true);}
    public static boolean submit(Activity a,Runnable job){
        try{pool.execute(job);return true;}
        catch(RejectedExecutionException full){Toast.makeText(a,"Очередь заполнена. Повторите позже",Toast.LENGTH_SHORT).show();return false;}
    }
    /** The same shape also marks keyboard and remote focus. */
    public static Drawable action(View v,int normal,int accent,int radius){
        int stroke=Math.max(2,Math.round(2*v.getResources().getDisplayMetrics().density));
        GradientDrawable card=new GradientDrawable();card.setColor(normal);card.setCornerRadius(radius);
        GradientDrawable focus=new GradientDrawable();focus.setColor(normal);focus.setCornerRadius(radius);
        focus.setStroke(stroke,accent);
        StateListDrawable states=new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused},focus);
        states.addState(new int[]{},card);
        return new RippleDrawable(android.content.res.ColorStateList.valueOf(0x45ffffff),states,null);
    }
    public static Drawable arrow(int color,boolean first){
        Path path=new Path();
        if(first){path.moveTo(3,10);path.lineTo(16,10);}
        path.moveTo(10,4);path.lineTo(16,10);path.lineTo(10,16);
        ShapeDrawable mark=new ShapeDrawable(new android.graphics.drawable.shapes.PathShape(path,20,20));
        Paint line=mark.getPaint();line.setAntiAlias(true);line.setStyle(Paint.Style.STROKE);
        line.setColor(color);line.setStrokeWidth(2);line.setStrokeCap(Paint.Cap.ROUND);
        return mark;
    }
    public static boolean motion(android.content.Context c){
        PowerManager pm=c.getSystemService(PowerManager.class);
        return c.getSharedPreferences("atlas.one.launcher",0).getInt("motion",0)!=1
            && !c.getSharedPreferences("workspace_ui",0).getBoolean("eco",false)
            && android.animation.ValueAnimator.areAnimatorsEnabled() && (pm==null||!pm.isPowerSaveMode());
    }
    public static void reveal(View v){
        v.animate().cancel();v.setAlpha(1);v.setTranslationY(0);
        if(!motion(v.getContext()))return;
        boolean slow=v.getContext().getSharedPreferences("atlas.one.launcher",0).getInt("motion",0)==2;
        v.setAlpha(.4f);v.setTranslationY(10*v.getResources().getDisplayMetrics().density);
        v.animate().alpha(1).translationY(0).setDuration(slow?345:205).setInterpolator(new android.view.animation.PathInterpolator(.2f,0,.12f,1)).start();
    }
    public static void menu(Activity a,String title,String[] labels,IntConsumer action){
        if(a.isFinishing()||a.isDestroyed())return;
        if(labels.length==0){Toast.makeText(a,"Пока пусто",Toast.LENGTH_SHORT).show();return;}
        AlertDialog d=new FieldDialog(a).setTitle(title).setItems(labels,(dialog,n)->{
            if(!a.isDestroyed()&&!a.isFinishing())action.accept(n);
        }).show();
        ListView list=d.getListView();list.requestFocus();
        if(!a.getSharedPreferences("workspace_ui",0).getBoolean("eco",false))reveal(list);
    }
}
