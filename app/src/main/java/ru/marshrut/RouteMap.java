package ru.marshrut;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import org.json.*;
import java.util.*;
import java.util.function.*;

/** Shared local route sketch. Measurement points live only in this view. */
final class RouteMap extends View {
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final Supplier<JSONArray> stops;
    private final List<double[]> ruler=new ArrayList<>();
    private double lat,lon,vertical,horizontal;
    private int highlight=-1;
    private float heading;
    private double hereLat=Double.NaN,hereLon;
    private boolean measuring;
    private Coverage bounds;
    Consumer<String> report;
    RouteMap(Context context,Supplier<JSONArray> rows){
        super(context);stops=rows;density=getResources().getDisplayMetrics().density;
        setBackgroundColor(0xff142b40);pen.setStrokeCap(Paint.Cap.ROUND);
        setContentDescription("Схема маршрута, север сверху");
    }
    void select(int index){highlight=index;invalidate();}
    void position(double latitude,double longitude,float orientation){
        hereLat=latitude;hereLon=longitude;heading=orientation;invalidate();
    }
    void orient(float orientation){heading=orientation;invalidate();}
    void coverage(Coverage extent){bounds=extent;invalidate();}
    void measure(boolean enabled){
        measuring=enabled;
        if(!enabled)ruler.clear();
        updated();
    }
    void undo(){if(!ruler.isEmpty())ruler.remove(ruler.size()-1);updated();}
    static double rulerLength(List<double[]> points){
        double total=0;
        for(int i=1;i<points.size();i++){
            double[] a=points.get(i-1),b=points.get(i);
            total+=Main.metres(a[0],a[1],b[0],b[1]);
        }
        return total;
    }
    private void updated(){
        if(report!=null)report.accept(measuring?"Касайтесь схемы • точек "+ruler.size()+" • "+Math.round(rulerLength(ruler))+" м":"Измерение завершено");
        invalidate();
    }
    private float x(double value){return (float)(getWidth()*.5+(value-lon)*horizontal);}
    private float y(double value){return (float)(getHeight()*.5-(value-lat)*vertical);}
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!measuring||horizontal<=0||vertical<=0)return super.onTouchEvent(e);
        if(e.getActionMasked()==MotionEvent.ACTION_UP){
            double a=lat-(e.getY()-getHeight()*.5)/vertical,b=lon+(e.getX()-getWidth()*.5)/horizontal;
            if(Math.abs(a)<=90&&Math.abs(b)<=180&&ruler.size()<500)ruler.add(new double[]{a,b});
            updated();performClick();
        }
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    private void line(Canvas c,double a,double b,double d,double e){
        int normal=0xff99f2c4;
        if(bounds==null){pen.setColor(normal);c.drawLine(x(b),y(a),x(e),y(d),pen);return;}
        pen.setColor(0xffff7866);
        c.drawLine(x(b),y(a),x(e),y(d),pen);
        c.save();
        c.clipRect(x(bounds.west),y(bounds.north),x(bounds.east),y(bounds.south));
        pen.setColor(normal);c.drawLine(x(b),y(a),x(e),y(d),pen);
        c.restore();
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        JSONArray rows=stops.get();int n=rows.length(),w=getWidth(),h=getHeight();
        double minLat=90,maxLat=-90,minLon=180,maxLon=-180;
        for(int i=0;i<n;i++){
            JSONArray row=rows.optJSONArray(i);double a=row.optDouble(1),b=row.optDouble(2);
            minLat=Math.min(minLat,a);maxLat=Math.max(maxLat,a);minLon=Math.min(minLon,b);maxLon=Math.max(maxLon,b);
        }
        if(Double.isFinite(hereLat)){
            minLat=Math.min(minLat,hereLat);maxLat=Math.max(maxLat,hereLat);
            minLon=Math.min(minLon,hereLon);maxLon=Math.max(maxLon,hereLon);
        }
        lat=(minLat+maxLat)/2;lon=(minLon+maxLon)/2;
        double factor=Math.max(.01,Math.cos(Math.toRadians(lat)));
        double spanX=Math.max(.001,(maxLon-minLon)*factor),spanY=Math.max(.001,maxLat-minLat);
        double inset=56*density;
        vertical=Math.max(1,heading==0?Math.min((w-inset)/spanX,(h-inset)/spanY):(Math.min(w,h)-inset)/Math.hypot(spanX,spanY));
        horizontal=vertical*factor;
        pen.setStyle(Paint.Style.FILL);pen.setTextSize(12*density);pen.setStrokeWidth(1);
        pen.setColor(0xff244057);
        for(int j=0;j<w;j+=Math.max(1,(int)(32*density)))c.drawLine(j,0,j,h,pen);
        for(int j=0;j<h;j+=Math.max(1,(int)(32*density)))c.drawLine(0,j,w,j,pen);
        c.save();c.rotate(-heading,w*.5f,h*.5f);
        if(bounds!=null){
            pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(2*density);pen.setColor(0xff72bfff);
            c.drawRect(x(bounds.west),y(bounds.north),x(bounds.east),y(bounds.south),pen);
            pen.setStyle(Paint.Style.FILL);
        }
        pen.setStrokeWidth(2.5f*density);
        for(int i=0;i<n;i++){
            JSONArray row=rows.optJSONArray(i),previous=rows.optJSONArray(i-1);
            double a=row.optDouble(1),b=row.optDouble(2);
            if(i>0&&Gpx.linked(previous,row))line(c,previous.optDouble(1),previous.optDouble(2),a,b);
            pen.setColor(bounds!=null&&!bounds.contains(a,b)?0xffff7866:0xffa5f4cc);
            c.drawCircle(x(b),y(a),(n>50?2:4)*density,pen);
            if(heading==0&&n<=35)c.drawText(""+(i+1),x(b)-4*density,y(a)-9*density,pen);
        }
        if(highlight>=0&&highlight<n){
            JSONArray row=rows.optJSONArray(highlight);
            pen.setColor(0xffffbf38);c.drawCircle(x(row.optDouble(2)),y(row.optDouble(1)),8*density,pen);
        }
        if(Double.isFinite(hereLat)){
            pen.setColor(Color.WHITE);c.drawCircle(x(hereLon),y(hereLat),9*density,pen);
            pen.setColor(0xff2679ec);c.drawCircle(x(hereLon),y(hereLat),6*density,pen);
        }
        pen.setColor(0xffffce63);
        for(int i=0;i<ruler.size();i++){
            double[] point=ruler.get(i);
            float px=x(point[1]),py=y(point[0]);
            if(i>0){double[] last=ruler.get(i-1);c.drawLine(x(last[1]),y(last[0]),px,py,pen);}
            c.drawCircle(px,py,5*density,pen);
        }
        c.restore();
        pen.setColor(Color.WHITE);c.drawText(heading==0?"↑ С":"Курс "+Math.round(heading)+"°",8*density,16*density,pen);
    }
}
