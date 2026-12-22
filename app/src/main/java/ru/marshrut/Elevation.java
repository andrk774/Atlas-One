package ru.marshrut;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

/** The graph cursor follows distance, the companion slider can select coincident points. */
final class Elevation extends View {
    private final JSONArray rows;
    private final double[] distances;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private double min=Double.POSITIVE_INFINITY,max=Double.NEGATIVE_INFINITY;
    private int index;
    private final SeekBar slider;
    Elevation(Main owner,JSONArray rows,SeekBar slider){
        super(owner);this.rows=rows;this.slider=slider;distances=Gpx.cumulative(rows);
        for(int i=0;i<rows.length();i++){
            double value=Gpx.height(rows.optJSONArray(i));
            if(Double.isFinite(value)){min=Math.min(min,value);max=Math.max(max,value);}
        }
        pen.setStrokeWidth(owner.dp(2));pen.setTextSize(owner.dp(13));setBackgroundColor(0xff142b40);
        setContentDescription("Высота по расстоянию. Переместите ползунок для выбора точки");
    }
    private float x(int i){
        double total=distances[distances.length-1];
        double ratio=total>0?distances[i]/total:i/(double)Math.max(1,distances.length-1);
        return (float)(12+(getWidth()-24)*ratio);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        float h=getHeight(),previous=Float.NaN;
        for(int i=0;i<rows.length();i++){
            JSONArray row=rows.optJSONArray(i);
            double value=Gpx.height(row);
            if(!Double.isFinite(value)){
                previous=Float.NaN;pen.setColor(0xffff906e);c.drawLine(x(i),h-15,x(i),h,pen);continue;
            }
            float y=max==min?h/2:(float)(12+(max-value)/(max-min)*(h-36));
            pen.setColor(0xff9decc1);
            if(Float.isFinite(previous)&&Gpx.linked(rows.optJSONArray(i-1),row))c.drawLine(x(i-1),previous,x(i),y,pen);
            c.drawCircle(x(i),y,4,pen);previous=y;
        }
        pen.setColor(0xffffca53);c.drawLine(x(index),0,x(index),h,pen);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN)getParent().requestDisallowInterceptTouchEvent(true);
        if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL)getParent().requestDisallowInterceptTouchEvent(false);
        int nearest=0;
        for(int i=1;i<distances.length;i++)if(Math.abs(x(i)-e.getX())<Math.abs(x(nearest)-e.getX()))nearest=i;
        slider.setProgress(nearest);
        if(e.getActionMasked()==MotionEvent.ACTION_UP)performClick();
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    static void show(Main owner){
        JSONArray rows=owner.stops;
        if(rows.length()==0){owner.say("Добавьте точки или откройте GPX");return;}
        LinearLayout group=new LinearLayout(owner);group.setOrientation(LinearLayout.VERTICAL);
        int margin=owner.dp(12);group.setPadding(margin,margin,margin,margin);
        RouteMap map=new RouteMap(owner,()->rows);
        TextView label=ru.tools.Fields.note(owner,"");
        SeekBar slider=new SeekBar(owner);slider.setMax(rows.length()-1);slider.setContentDescription("Выбрать точку трека");
        Elevation graph=new Elevation(owner,rows,slider);
        group.addView(map,-1,owner.dp(176));group.addView(label);
        group.addView(graph,-1,owner.dp(112));group.addView(slider,-1,owner.dp(48));
        String legend=Double.isFinite(graph.min)?Math.round(graph.min)+" – "+Math.round(graph.max)+" м. Красные штрихи • нет высоты.":"Высоты в треке отсутствуют.";
        group.addView(ru.tools.Fields.note(owner,legend));
        SeekBar.OnSeekBarChangeListener listener=new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int i,boolean user){
                graph.index=i;graph.invalidate();map.select(i);
                JSONArray row=rows.optJSONArray(i);double height=Gpx.height(row);
                label.setText((i+1)+". "+row.optString(0)+" • "+Math.round(graph.distances[i])+" м от старта • "+
                    (Double.isFinite(height)?"высота "+Math.round(height)+" м":"высота неизвестна"));
            }
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){}
        };
        slider.setOnSeekBarChangeListener(listener);listener.onProgressChanged(slider,0,false);
        ScrollView scroll=new ScrollView(owner);scroll.addView(group);
        new ru.tools.FieldDialog(owner).setTitle("Профиль высоты").setView(scroll).setPositiveButton("Закрыть",null).show();
    }
}
