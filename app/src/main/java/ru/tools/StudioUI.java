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
        return ru.atlas.one.LocalUsers.prefs(c,"atlas.one.launcher").getInt("motion",0)!=1
            && !c.getSharedPreferences("workspace_ui",0).getBoolean("eco",false)
            && android.animation.ValueAnimator.areAnimatorsEnabled() && (pm==null||!pm.isPowerSaveMode());
    }
    public static void reveal(View v){
        v.animate().cancel();v.setAlpha(1);v.setTranslationY(0);
        if(!motion(v.getContext()))return;
        boolean slow=ru.atlas.one.LocalUsers.prefs(v.getContext(),"atlas.one.launcher").getInt("motion",0)==2;
        v.setAlpha(.4f);v.setTranslationY(10*v.getResources().getDisplayMetrics().density);
        v.animate().alpha(1).translationY(0).setDuration(slow?345:205).setInterpolator(new android.view.animation.PathInterpolator(.2f,0,.12f,1)).start();
    }
    /** Draw the check only after the verified archive has been published. */
    public static void success(TextView target){
        final int size=Math.round(30*target.getResources().getDisplayMetrics().density);
        final int ink=new ru.atlas.one.OnePalette(target.getContext()).accent;
        Drawable check=new Drawable(){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            public void draw(Canvas canvas){
                Rect area=getBounds();
                canvas.save();canvas.translate(area.left,area.top);canvas.scale(area.width()/30f,area.height()/30f);
                paint.setColor(ink);paint.setStrokeWidth(2.7f);paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
                Path full=new Path();full.moveTo(4,15);full.lineTo(12,23);full.lineTo(26,7);
                PathMeasure measure=new PathMeasure(full,false);Path part=new Path();
                measure.getSegment(0,measure.getLength()*getLevel()/10000f,part,true);canvas.drawPath(part,paint);
                canvas.restore();
            }
            protected boolean onLevelChange(int value){invalidateSelf();return true;}
            public void setAlpha(int alpha){paint.setAlpha(alpha);}
            public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);}
            @SuppressWarnings("deprecation") public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        };
        check.setBounds(0,0,size,size);target.setCompoundDrawablesRelative(check,null,null,null);
        if(motion(target.getContext()))android.animation.ObjectAnimator.ofInt(check,"level",0,10000).setDuration(330).start();
        else check.setLevel(10000);
        target.postDelayed(()->{if(target.getCompoundDrawablesRelative()[0]==check)target.setCompoundDrawablesRelative(null,null,null,null);},2600);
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
